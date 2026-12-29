package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.Constants;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.anim.AnchorPoints;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

public final class Trails {
	private static final List<Laying> trails = new ArrayList<>();
	private static final Function<Look, RenderType> TYPES = Util.memoize(Trails::type);
	private static final ResourceLocation PLAIN = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
	private static ShaderInstance shader;
	private static final RenderStateShard.ShaderStateShard SHADER = new RenderStateShard.ShaderStateShard(() -> shader);
	// the hand pass starts with a cleared depth buffer, at the far end only pixels without arm or item pass
	private static final RenderStateShard.LayeringStateShard BEHIND_HANDS = new RenderStateShard.LayeringStateShard("ucm_behind_hands",
		() -> GL11.glDepthRange(1, 1), () -> GL11.glDepthRange(0, 1));
	// own clock, the level's game time jumps when the server syncs it
	private static int ticks, frame;
	private static double now;

	// vanilla ones either cut faint alpha and add fog, or read the lightmap wrong
	public static void register(RegisterShadersEvent event) {
		try {
			var id = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "trail");
			event.registerShader(new ShaderInstance(event.getResourceProvider(), id, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP), loaded -> shader = loaded);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	static Laying lay(Entity entity, EffectFile.Trail layer) {
		Laying trail = new Laying(entity, layer);
		trails.add(trail);
		return trail;
	}

	static void tick() {
		ticks++;
	}

	public static boolean anyInHand() {
		for (Laying trail : trails) {
			for (Strip strip : trail.strips) {
				if (strip.hand) return true;
			}
		}
		return false;
	}

	static void clear() {
		trails.clear();
	}

	// after the particles, this frame's anchors are all known by then
	public static void world(RenderLevelStageEvent event) {
		double last = now;
		now = (ticks + event.getPartialTick().getGameTimeDeltaPartialTick(false)) / 20.0;
		frame++;
		Vec3 camera = event.getCamera().getPosition();
		for (Laying trail : trails) {
			// the ribbon waits with a blade frozen in a hitstop
			if (PoseHold.held(trail.entity)) trail.waited += now - last;
			trail.strips.forEach(strip -> strip.ribbon.drop(trail.time()));
			trail.strips.removeIf(strip -> strip.ribbon.size() == 0);
			trail.sample(false);
			trail.draw(false, camera);
		}
		trails.removeIf(trail -> trail.stopped && trail.strips.isEmpty());
	}

	// first person ribbons live in the camera space of the hand pass
	public static void hands() {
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
			.setTextureState(new RenderStateShard.TextureStateShard(look.textured ? TextureAtlas.LOCATION_PARTICLES : PLAIN, false, false))
			.setTransparencyState(look.blend == EffectFile.Blend.ADD ? RenderStateShard.LIGHTNING_TRANSPARENCY : RenderStateShard.TRANSLUCENT_TRANSPARENCY)
			.setLightmapState(RenderStateShard.LIGHTMAP)
			.setCullState(RenderStateShard.NO_CULL)
			.setWriteMaskState(RenderStateShard.COLOR_WRITE)
			.setLayeringState(look.hand ? BEHIND_HANDS : RenderStateShard.NO_LAYERING)
			// fabulous graphics sorts the world by target, the hands come after that
			.setOutputState(look.hand ? RenderStateShard.MAIN_TARGET : RenderStateShard.PARTICLES_TARGET);
		return RenderType.create("ucm_trail", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, VertexFormat.Mode.QUADS, 1536, state.createCompositeState(false));
	}

	private record Look(boolean textured, EffectFile.Blend blend, boolean hand) {
	}

	private record Strip(Ribbon ribbon, boolean hand) {
	}

	static final class Laying {
		private final Entity entity;
		private final EffectFile.Trail layer;
		private final AnchorPoints.Spot from, to;
		private final List<Strip> strips = new ArrayList<>();
		private boolean stopped;
		private float alpha;
		private double waited;
		private int sampled;
		private Vec3 base = Vec3.ZERO;

		private Laying(Entity entity, EffectFile.Trail layer) {
			this.entity = entity;
			this.layer = layer;
			from = AnchorPoints.follow(entity, layer.hand(), layer.from(), layer.edge());
			to = AnchorPoints.follow(entity, layer.hand(), layer.to(), layer.edge());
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
		}

		private double time() {
			return now - waited;
		}

		private void sample(boolean hand) {
			if (stopped || !from.drawn() || !to.drawn() || from.firstPerson() != hand || to.firstPerson() != hand) return;
			if (!UCMClientConfig.WEAPON_TRAILS.get() || !from.sided() || !to.sided()) return;
			Vec3 start = hand ? inHand(from) : from.world(), end = hand ? inHand(to) : to.world();
			// no flat sheet across a teleport or frames out of view
			if (strips.isEmpty() || strips.getLast().hand != hand || sampled != frame - 1 || start.distanceToSqr(base) > 16)
				strips.add(new Strip(new Ribbon(layer.linger(), layer.width(), layer.taper(), layer.color(), layer.endColor()), hand));
			sampled = frame;
			base = start;
			int light = LightTexture.FULL_BRIGHT;
			if (!layer.glow()) {
				BlockPos pos = BlockPos.containing(hand ? entity.getEyePosition() : start.lerp(end, 0.5));
				light = LevelRenderer.getLightColor(entity.level(), pos);
			}
			strips.getLast().ribbon.add(start, end, time(), light);
		}

		private static Vec3 inHand(AnchorPoints.Spot spot) {
			Vector3f pos = spot.hand();
			return new Vec3(pos.x, pos.y, pos.z);
		}

		private void draw(boolean hand, Vec3 camera) {
			Minecraft minecraft = Minecraft.getInstance();
			TextureAtlasSprite sprite = null;
			if (layer.texture() != null) {
				TextureAtlas atlas = (TextureAtlas) minecraft.getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES);
				sprite = atlas.getSprite(layer.texture());
			}
			RenderType type = TYPES.apply(new Look(sprite != null, layer.blend(), hand));
			MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
			for (Strip strip : strips) {
				if (strip.hand != hand) continue;
				List<Ribbon.Vertex> quads = strip.ribbon.quads(time(), alpha);
				if (quads.isEmpty()) continue;
				VertexConsumer buffer = buffers.getBuffer(type);
				for (Ribbon.Vertex vertex : quads) {
					Vec3 pos = vertex.pos().subtract(camera);
					buffer.addVertex((float) pos.x, (float) pos.y, (float) pos.z).setColor(vertex.color());
					// white.png is white everywhere
					if (sprite == null) buffer.setUv(vertex.u(), vertex.v());
					else buffer.setUv(sprite.getU(vertex.u()), sprite.getV(vertex.v()));
					buffer.setLight(vertex.light());
				}
				buffers.endBatch(type);
			}
		}
	}

	private Trails() {
	}
}
