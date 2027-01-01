package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.Constants;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.anim.AnchorPoints;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.alexander.ucm.neoforge.client.anim.SeeThrough;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

public final class Trails {
	private static final Function<Look, RenderType> TYPES = Util.memoize(Trails::type);
	private static final ResourceLocation PLAIN = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
	private static ShaderInstance shader;
	private static final RenderStateShard.ShaderStateShard SHADER = new RenderStateShard.ShaderStateShard(() -> shader);
	// the hand pass starts with a cleared depth buffer, at the far end only pixels without arm or item pass
	private static final RenderStateShard.LayeringStateShard BEHIND_HANDS = new RenderStateShard.LayeringStateShard("ucm_behind_hands", () -> {
		if (!SeeThrough.shaders()) GL11.glDepthRange(1, 1);
		// Iris squashes the hands into 0.44 to 0.56, a whole body keeps its real depth
		else if (!FirstPerson.on()) GL11.glDepthRange(0.6, 0.6);
	}, () -> GL11.glDepthRange(0, 1));
	// fabulous graphics only puts its particle target together for the level, the editor preview would lose them
	private static final RenderStateShard.OutputStateShard WORLD = new RenderStateShard.OutputStateShard("ucm_world", () -> {
		if (EffectStage.drawing == EffectStage.GAME) RenderStateShard.PARTICLES_TARGET.setupRenderState();
	}, () -> {
		if (EffectStage.drawing == EffectStage.GAME) RenderStateShard.PARTICLES_TARGET.clearRenderState();
	});
	private final EffectStage stage;
	private final List<Laying> trails = new ArrayList<>();
	private int frame;
	private double now;

	Trails(EffectStage stage) {
		this.stage = stage;
	}

	// vanilla ones either cut faint alpha and add fog, or read the lightmap wrong
	public static void register(RegisterShadersEvent event) {
		try {
			var id = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "trail");
			event.registerShader(new ShaderInstance(event.getResourceProvider(), id, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP), loaded -> shader = loaded);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	Laying lay(Entity entity, EffectFile.Trail layer, @Nullable Vec3 contact, double length) {
		Laying trail = new Laying(entity, layer, contact, length);
		trails.add(trail);
		return trail;
	}

	void tick() {
		for (Laying trail : trails) {
			if (Double.isNaN(trail.begun)) trail.begun = stage.ticks();
		}
	}

	public boolean anyInHand() {
		for (Laying trail : trails) {
			for (Strip strip : trail.strips) {
				if (strip.hand) return true;
			}
		}
		return false;
	}

	void clear() {
		trails.clear();
	}

	// after the particles or later, this frame's anchors are all known by then
	public void world(Vec3 camera) {
		lay();
		draw(camera);
	}

	// one sample of every anchor at the stage's time
	public void lay() {
		double last = now;
		now = stage.clock();
		frame++;
		for (Laying trail : trails) {
			if (Double.isNaN(trail.begun)) trail.begun = now * 20;
			// a frozen swing still has the rest of its arc to go
			double laid = now * 20 - trail.begun - ClientAnimations.lag(trail.entity.getId(), stage.now());
			if (laid >= trail.length) trail.stop();
			// the ribbon waits with a frozen blade, your own hits freeze it without a PoseHold
			if (PoseHold.held(trail.entity) || ClientAnimations.frozen(trail.entity.getId(), stage.now())) trail.waited += now - last;
			trail.strips.forEach(strip -> strip.ribbon.drop(trail.time()));
			trail.strips.removeIf(strip -> strip.ribbon.size() == 0);
			// an anchor out of view for a while ends its strip, or it would come back at full alpha
			if (!trail.stopped && trail.sampled < frame - 1 && !trail.strips.isEmpty()) trail.strips.getLast().ribbon.stop(trail.time());
			trail.sample(false);
		}
		trails.removeIf(Laying::gone);
	}

	public void draw(Vec3 camera) {
		for (Laying trail : trails) trail.draw(false, camera);
	}

	// first person ribbons live in the camera space of the hand pass
	public void hands() {
		if (!Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
		Matrix4fStack view = RenderSystem.getModelViewStack();
		view.pushMatrix().identity();
		RenderSystem.applyModelViewMatrix();
		if (anyInHand()) SeeThrough.stamp();
		for (Laying trail : trails) {
			trail.sample(true);
			trail.draw(true, Vec3.ZERO);
		}
		view.popMatrix();
		RenderSystem.applyModelViewMatrix();
	}

	// glow is in the sample's light, so it needs no type of its own
	private static RenderType type(Look look) {
		var state = RenderType.CompositeState.builder()
			.setShaderState(SHADER)
			.setTextureState(new RenderStateShard.TextureStateShard(look.texture, false, false))
			.setTransparencyState(look.blend == EffectFile.Blend.ADD ? RenderStateShard.LIGHTNING_TRANSPARENCY : RenderStateShard.TRANSLUCENT_TRANSPARENCY)
			.setLightmapState(RenderStateShard.LIGHTMAP)
			.setCullState(RenderStateShard.NO_CULL)
			.setWriteMaskState(RenderStateShard.COLOR_WRITE)
			.setLayeringState(look.hand ? BEHIND_HANDS : RenderStateShard.NO_LAYERING)
			// fabulous graphics sorts the world by target, the hands come after that
			.setOutputState(look.hand ? RenderStateShard.MAIN_TARGET : WORLD);
		return RenderType.create("ucm_trail", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, VertexFormat.Mode.QUADS, 1536, state.createCompositeState(false));
	}

	// the trail shader without ramp, rim or ragged edge for flat world looks, plain color without a particle sprite
	// end the batch before asking again, the uniforms are shared
	static RenderType flat(@Nullable ResourceLocation particle, EffectFile.Blend blend) {
		TextureAtlasSprite sprite = particleSprite(particle);
		sprite(sprite);
		return flatType(sprite == null ? PLAIN : TextureAtlas.LOCATION_PARTICLES, blend);
	}

	// a whole image, like a decal's
	static RenderType image(ResourceLocation texture, EffectFile.Blend blend) {
		sprite(null);
		return flatType(texture, blend);
	}

	private static RenderType flatType(ResourceLocation texture, EffectFile.Blend blend) {
		shader.safeGetUniform("RampSize").set(0F);
		shader.safeGetUniform("Rim").set(0F);
		shader.safeGetUniform("Ragged").set(0F);
		return TYPES.apply(new Look(texture, blend, false));
	}

	@Nullable
	private static TextureAtlasSprite particleSprite(@Nullable ResourceLocation id) {
		if (id == null) return null;
		TextureAtlas atlas = (TextureAtlas) Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES);
		return atlas.getSprite(id);
	}

	// the shader gets 0 to 1 along and across, a whole image needs no sprite
	private static void sprite(@Nullable TextureAtlasSprite sprite) {
		if (sprite == null) shader.safeGetUniform("Sprite").set(0F, 0F, 1F, 1F);
		else shader.safeGetUniform("Sprite").set(sprite.getU0(), sprite.getV0(), sprite.getU1(), sprite.getV1());
	}

	private record Look(ResourceLocation texture, EffectFile.Blend blend, boolean hand) {
	}

	private record Strip(Ribbon ribbon, boolean hand) {
	}

	final class Laying {
		private final Entity entity;
		private final EffectFile.Trail layer;
		// in ticks
		private final double length;
		private final AnchorPoints.Spot from, to;
		private final List<Strip> strips = new ArrayList<>();
		// first tick or frame after it was laid
		private double begun = Double.NaN;
		private boolean stopped;
		private float alpha;
		private double waited;
		private int sampled;
		private double sampledAt;
		// the newest sample's start, a streak's way is measured from it
		private Vec3 base = Vec3.ZERO, across = Vec3.ZERO;

		private Laying(Entity entity, EffectFile.Trail layer, @Nullable Vec3 contact, double length) {
			this.entity = entity;
			this.layer = layer;
			this.length = length;
			from = spot(layer.from(), contact);
			to = layer.streak() > 0 ? from : spot(layer.to(), contact);
		}

		private AnchorPoints.Spot spot(EffectFile.Anchor anchor, @Nullable Vec3 contact) {
			if (anchor != EffectFile.Anchor.Point.CONTACT) return stage.anchors.follow(entity, layer.hand(), anchor, layer.edge());
			return contact != null ? stage.anchors.fixed(entity, contact)
				: stage.anchors.follow(entity, layer.hand(), EffectFile.Anchor.Point.ENTITY, layer.edge());
		}

		void alpha(float alpha) {
			this.alpha = Math.clamp(alpha, 0, 1);
		}

		// what is laid still fades out
		void stop() {
			if (stopped) return;
			stopped = true;
			from.stop();
			to.stop();
			strips.forEach(strip -> strip.ribbon.stop(time()));
		}

		boolean gone() {
			return stopped && strips.isEmpty();
		}

		private double time() {
			return now - waited;
		}

		private void sample(boolean hand) {
			if (stopped || !from.drawn() || !to.drawn()) return;
			// a fixed end goes along with the other one
			boolean inHand = from.firstPerson() || to.firstPerson();
			if (inHand != hand || !from.fixed() && from.firstPerson() != hand || !to.fixed() && to.firstPerson() != hand) return;
			if (!UCMClientConfig.WEAPON_TRAILS.get() || !from.sided() || !to.sided()) return;
			Vec3 start = hand ? inHand(from) : from.world(), end = hand ? inHand(to) : to.world();
			// no flat sheet across a teleport or frames out of view
			// a fast arrow gets far between two slow frames
			double far = layer.streak() > 0 ? 4 + entity.getDeltaMovement().length() * (now - sampledAt) * 20 : 4;
			boolean broken = sampled != frame - 1 || start.distanceToSqr(base) > far * far;
			if (layer.streak() > 0) {
				Vec3 point = start, way = point.subtract(base);
				if (layer.ground()) {
					// the hand pass has no ground
					if (hand) return;
					BlockHitResult ground = stage.level().clip(new ClipContext(point.add(0, 0.5, 0), point.add(0, -1.5, 0), ClipContext.Block.COLLIDER,
						ClipContext.Fluid.NONE, entity));
					if (ground.getType() == HitResult.Type.MISS) return;
					point = new Vec3(point.x, ground.getLocation().y + 0.02, point.z);
					way = way.multiply(1, 0, 1);
				}
				sampled = frame;
				sampledAt = now;
				// the first frame only says where it was
				if (broken) {
					if (!strips.isEmpty()) strips.getLast().ribbon.stop(time());
					base = start;
					across = Vec3.ZERO;
					return;
				}
				// standing still lays nothing, slow moves add up
				if (way.lengthSqr() < 1.0E-5) return;
				Vec3 view = layer.ground() ? new Vec3(0, 1, 0)
					: hand ? point : point.subtract(stage.camera().getPosition());
				Vec3 side = way.normalize().cross(view.normalize()).normalize();
				base = start;
				if (side.equals(Vec3.ZERO)) return;
				// turning back would twist the ribbon
				if (side.dot(across) < 0) side = side.reverse();
				// only a new ribbon has no side yet
				broken = across == Vec3.ZERO;
				across = side;
				start = point.subtract(side.scale(layer.streak() / 2));
				end = point.add(side.scale(layer.streak() / 2));
			} else {
				base = start;
			}
			if (strips.isEmpty() || strips.getLast().hand != hand || broken) {
				if (!strips.isEmpty()) strips.getLast().ribbon.stop(time());
				Ribbon ribbon = new Ribbon(layer.linger(), layer.width(), layer.taper(), layer.color(), layer.endColor(),
					layer.solid(), layer.ragged(), layer.out());
				strips.add(new Strip(ribbon, hand));
			}
			sampled = frame;
			sampledAt = now;
			int light = LightTexture.FULL_BRIGHT;
			if (!layer.glow()) {
				BlockPos pos = BlockPos.containing(hand ? entity.getEyePosition() : start.lerp(end, 0.5));
				light = LevelRenderer.getLightColor(stage.level(), pos);
			}
			strips.getLast().ribbon.add(start, end, time(), light);
		}

		private static Vec3 inHand(AnchorPoints.Spot spot) {
			Vector3f pos = spot.hand();
			return new Vec3(pos.x, pos.y, pos.z);
		}

		private void draw(boolean hand, Vec3 camera) {
			if (strips.stream().noneMatch(strip -> strip.hand == hand)) return;
			Minecraft minecraft = Minecraft.getInstance();
			TextureAtlasSprite sprite = particleSprite(layer.texture());
			RenderType type = TYPES.apply(new Look(sprite != null ? TextureAtlas.LOCATION_PARTICLES : PLAIN, layer.blend(), hand));
			MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
			surface(sprite);
			for (Strip strip : strips) {
				if (strip.hand != hand) continue;
				List<Ribbon.Vertex> quads = strip.ribbon.quads(time(), alpha);
				if (quads.isEmpty()) continue;
				shader.safeGetUniform("Laid").set(strip.ribbon.laid());
				shader.safeGetUniform("Span").set(strip.ribbon.length());
				shader.safeGetUniform("Gone").set(strip.ribbon.gone(time()));
				VertexConsumer buffer = buffers.getBuffer(type);
				for (Ribbon.Vertex vertex : quads) {
					Vec3 pos = vertex.pos().subtract(camera);
					buffer.addVertex((float) pos.x, (float) pos.y, (float) pos.z).setColor(vertex.color())
						.setUv(vertex.u(), vertex.v()).setLight(vertex.light());
				}
				buffers.endBatch(type);
			}
		}

		// the parts of the look that are the same for every strip
		private void surface(TextureAtlasSprite sprite) {
			sprite(sprite);
			// a float holds a whole 0xRRGGBB
			float[] stops = new float[8];
			for (int i = 0; i < layer.ramp().size(); i++) stops[i] = layer.ramp().get(i);
			shader.safeGetUniform("RampLow").set(stops[0], stops[1], stops[2], stops[3]);
			shader.safeGetUniform("RampHigh").set(stops[4], stops[5], stops[6], stops[7]);
			shader.safeGetUniform("RampSize").set((float) layer.ramp().size());
			int rim = layer.rimColor();
			shader.safeGetUniform("RimColor").set(FastColor.ARGB32.red(rim) / 255F, FastColor.ARGB32.green(rim) / 255F, FastColor.ARGB32.blue(rim) / 255F);
			shader.safeGetUniform("Rim").set(layer.rim());
			shader.safeGetUniform("Ragged").set(layer.ragged());
			shader.safeGetUniform("Grain").set(layer.grain());
		}
	}
}
