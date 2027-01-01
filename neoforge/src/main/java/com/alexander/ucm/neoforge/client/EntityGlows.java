package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.Constants;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.mixin.CompositeRenderTypeAccessor;
import com.alexander.ucm.mixin.CompositeStateAccessor;
import com.alexander.ucm.mixin.TextureStateAccessor;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexMultiConsumer;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;

// auras and item glows, copies of what gets drawn that go on top once the originals are on screen
public final class EntityGlows {
	private static final ResourceLocation WISPS = Constants.id("textures/gui/wisps.png");
	private static final String FOLDER = "textures/auras/";
	private static final BiFunction<ResourceLocation, RenderStateShard.TransparencyStateShard, RenderType> AURA = Util.memoize(
		(texture, transparency) -> type("ucm_aura", texture, transparency, RenderStateShard.LEQUAL_DEPTH_TEST));
	// the slot keeps several glows on one item out of each other's buffer
	private static final BiFunction<ResourceLocation, Integer, RenderType> ITEM = Util.memoize(
		(texture, slot) -> type("ucm_item_glow", texture, RenderStateShard.ADDITIVE_TRANSPARENCY, RenderStateShard.EQUAL_DEPTH_TEST));
	private static final LinkedHashMap<RenderType, ByteBufferBuilder> BUFFERS = new LinkedHashMap<>();
	private static final MultiBufferSource.BufferSource SOURCE = MultiBufferSource.immediateWithBuffers(BUFFERS, new ByteBufferBuilder(256));
	// only while the level or your hands draw, a copy from a screen or a shadow pass would show up in the world
	public static boolean drawing;

	public static MultiBufferSource aura(Entity entity, MultiBufferSource buffers) {
		List<EntityLooks.Shown> looks = EffectStage.drawing.looks.of(entity);
		if (looks.isEmpty() || !drawing) return buffers;
		List<Aura> auras = new ArrayList<>();
		for (EntityLooks.Shown look : looks) {
			EffectFile.EntityLook layer = look.layer();
			float amount = look.amount();
			if (layer.look() != EffectFile.EntityLook.Look.AURA || amount <= 0) continue;
			ResourceLocation texture = layer.texture() == null ? WISPS : file(layer.texture());
			if (missing(texture)) continue;
			boolean add = layer.blend() == EffectFile.Blend.ADD;
			RenderType type = AURA.apply(texture, add ? RenderStateShard.ADDITIVE_TRANSPARENCY : RenderStateShard.TRANSLUCENT_TRANSPARENCY);
			auras.add(new Aura(type, layer.size() / 16, color(layer, amount, add), scroll(layer.scroll().x), scroll(layer.scroll().y)));
		}
		if (auras.isEmpty()) return buffers;
		// eyes and clothes layers draw the same faces again, one copy is enough
		Set<Face> seen = new HashSet<>();
		return type -> {
			VertexConsumer buffer = buffers.getBuffer(type);
			if (HitFlash.drawingItem || type.format() != DefaultVertexFormat.NEW_ENTITY || type.mode() != VertexFormat.Mode.QUADS) return buffer;
			return VertexMultiConsumer.create(new Inflated(auras, seen), HitFlash.keep(buffers, type, buffer));
		};
	}

	public static MultiBufferSource itemGlow(@Nullable LivingEntity entity, ItemDisplayContext context, boolean left, PoseStack pose, MultiBufferSource buffers) {
		if (!drawing || entity == null || context == ItemDisplayContext.HEAD || context == ItemDisplayContext.GUI || context == ItemDisplayContext.FIXED) return buffers;
		List<EntityLooks.Shown> looks = EffectStage.drawing.looks.of(entity);
		if (looks.isEmpty()) return buffers;
		InteractionHand hand = (left ? HumanoidArm.LEFT : HumanoidArm.RIGHT) == entity.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
		List<EntityLooks.Shown> glows = looks.stream()
			.filter(look -> look.layer().look() == EffectFile.EntityLook.Look.ITEM_GLOW && look.layer().hand() == hand && look.amount() > 0)
			.toList();
		if (glows.isEmpty()) return buffers;
		PoseStack.Pose around = pose.last().copy();
		return type -> {
			VertexConsumer buffer = buffers.getBuffer(type);
			if (type.format() != DefaultVertexFormat.NEW_ENTITY) return buffer;
			Optional<ResourceLocation> own = texture(type);
			if (own.isEmpty()) return buffer;
			buffer = HitFlash.keep(buffers, type, buffer);
			for (int i = 0; i < glows.size(); i++) {
				EffectFile.EntityLook layer = glows.get(i).layer();
				int color = color(layer, glows.get(i).amount(), true);
				VertexConsumer glow;
				if (layer.texture() == null) glow = new Glow(buffer(ITEM.apply(own.get(), i)), color, 0, 0);
				else {
					ResourceLocation texture = file(layer.texture());
					if (missing(texture)) continue;
					Glow scrolled = new Glow(buffer(ITEM.apply(texture, i)), color, scroll(layer.scroll().x), scroll(layer.scroll().y));
					// the item's own uvs point into an atlas, these lay the picture over it
					glow = new SheetedDecalTextureGenerator(scrolled, around, 1);
				}
				buffer = VertexMultiConsumer.create(glow, buffer);
			}
			return buffer;
		};
	}

	static Optional<ResourceLocation> texture(RenderType type) {
		if (!(type instanceof CompositeRenderTypeAccessor composite)) return Optional.empty();
		var state = (CompositeStateAccessor) (Object) composite.ucm$state();
		return ((TextureStateAccessor) state.ucm$textureState()).ucm$texture();
	}

	public static void flush() {
		SOURCE.endBatch();
		EntityOverlays.flush();
	}

	static VertexConsumer buffer(RenderType type) {
		BUFFERS.computeIfAbsent(type, key -> new ByteBufferBuilder(1536));
		return SOURCE.getBuffer(type);
	}

	private static ResourceLocation file(ResourceLocation texture) {
		return texture.withPath(path -> FOLDER + path + ".png");
	}

	static boolean missing(ResourceLocation texture) {
		return Minecraft.getInstance().getTextureManager().getTexture(texture) == MissingTextureAtlasSprite.getTexture();
	}

	// additive ignores alpha, so it fades by darkening
	private static int color(EffectFile.EntityLook layer, float amount, boolean add) {
		int color = layer.color();
		if (!add) return FastColor.ARGB32.color(Math.round(amount * 255), color);
		return FastColor.ARGB32.color(255, Math.round(FastColor.ARGB32.red(color) * amount), Math.round(FastColor.ARGB32.green(color) * amount),
			Math.round(FastColor.ARGB32.blue(color) * amount));
	}

	static float scroll(float speed) {
		return (float) (EffectStage.drawing.clock() * speed % 1);
	}

	// the energy swirl shader, without its depth write so auras stack in any order
	private static RenderType type(String name, ResourceLocation texture, RenderStateShard.TransparencyStateShard transparency,
		RenderStateShard.DepthTestStateShard depth) {
		var state = RenderType.CompositeState.builder()
			.setShaderState(RenderStateShard.RENDERTYPE_ENERGY_SWIRL_SHADER)
			.setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
			.setTransparencyState(transparency)
			.setDepthTestState(depth)
			.setLightmapState(RenderStateShard.LIGHTMAP)
			.setOverlayState(RenderStateShard.OVERLAY)
			.setWriteMaskState(RenderStateShard.COLOR_WRITE);
		return RenderType.create(name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, state.createCompositeState(false));
	}

	private record Aura(RenderType type, float size, int color, float u, float v) {
	}

	private record Face(Vector3f center, Vector3f normal) {
	}

	private static final class Glow extends VertexConsumerWrapper {
		private final int color;
		private final float u, v;

		private Glow(VertexConsumer parent, int color, float u, float v) {
			super(parent);
			this.color = color;
			this.u = u;
			this.v = v;
		}

		@Override
		public VertexConsumer setColor(int red, int green, int blue, int alpha) {
			return super.setColor(FastColor.ARGB32.red(color), FastColor.ARGB32.green(color), FastColor.ARGB32.blue(color), FastColor.ARGB32.alpha(color));
		}

		@Override
		public VertexConsumer setUv(float x, float y) {
			return super.setUv(x + u, y + v);
		}

		@Override
		public VertexConsumer setUv2(int block, int sky) {
			return super.setUv2(LightTexture.FULL_BRIGHT & 0xFFFF, LightTexture.FULL_BRIGHT >> 16);
		}
	}

	// takes a quad and pushes its copies out, the same shape a bigger cube would have
	private static final class Inflated implements VertexConsumer {
		private final List<Aura> auras;
		private final Set<Face> seen;
		private final Vector3f[] corners = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
		private final float[] us = new float[4], vs = new float[4];
		private int count;

		private Inflated(List<Aura> auras, Set<Face> seen) {
			this.auras = auras;
			this.seen = seen;
		}

		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			corners[count].set(x, y, z);
			return this;
		}

		@Override
		public VertexConsumer setColor(int red, int green, int blue, int alpha) {
			return this;
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			us[count] = u;
			vs[count] = v;
			return this;
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			return this;
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			return this;
		}

		// the normal is the last thing a vertex gets
		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			if (++count < 4) return this;
			count = 0;
			Vector3f normal = new Vector3f(x, y, z);
			Vector3f center = new Vector3f(corners[0]).add(corners[1]).add(corners[2]).add(corners[3]).div(4);
			if (!seen.add(new Face(center, normal))) return this;
			Vector3f across = direction(corners[1]), down = direction(corners[3]);
			Vector3f[] out = new Vector3f[4];
			for (int i = 0; i < 4; i++) {
				Vector3f from = new Vector3f(corners[i]).sub(center);
				out[i] = new Vector3f(across).mul(Math.signum(from.dot(across)))
					.add(new Vector3f(down).mul(Math.signum(from.dot(down))))
					.add(normal);
			}
			for (Aura aura : auras) {
				VertexConsumer buffer = buffer(aura.type);
				for (int i = 0; i < 4; i++) {
					Vector3f at = new Vector3f(out[i]).mul(aura.size).add(corners[i]);
					buffer.addVertex(at.x, at.y, at.z, aura.color, us[i] + aura.u, vs[i] + aura.v, OverlayTexture.NO_OVERLAY, LightTexture.FULL_BRIGHT, x, y, z);
				}
			}
			return this;
		}

		// flat parts have edges of no length
		private Vector3f direction(Vector3f to) {
			Vector3f edge = new Vector3f(to).sub(corners[0]);
			return edge.lengthSquared() < 1.0E-12F ? edge.zero() : edge.normalize();
		}
	}

	private EntityGlows() {
	}
}
