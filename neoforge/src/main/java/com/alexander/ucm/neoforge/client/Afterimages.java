package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.mixin.CompositeRenderTypeAccessor;
import com.alexander.ucm.mixin.CompositeStateAccessor;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexMultiConsumer;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;

// frozen copies of mobs that stay in the world while an afterimage look runs
public final class Afterimages {
	private static final int PER_ENTITY = 12, IN_WORLD = 64;
	// away from the camera, the mob wins over a copy that lies right on it
	private static final RenderStateShard.LayeringStateShard BEHIND = new RenderStateShard.LayeringStateShard("ucm_behind", () -> {
		RenderSystem.polygonOffset(1, 10);
		RenderSystem.enablePolygonOffset();
	}, () -> {
		RenderSystem.polygonOffset(0, 0);
		RenderSystem.disablePolygonOffset();
	});
	private static final BiFunction<ResourceLocation, EffectFile.Blend, RenderType> TYPES = Util.memoize(Afterimages::type);
	// oldest first
	private static final List<Copy> copies = new ArrayList<>();

	// records what the mob is drawn with when a copy is due
	public static MultiBufferSource capture(Entity entity, float partialTick, MultiBufferSource buffers) {
		List<EntityLooks.Shown> looks = EffectStage.GAME.looks.of(entity);
		if (looks.isEmpty() || !EntityGlows.drawing || entity == FirstPerson.drawing || PoseHold.held(entity)) return buffers;
		double now = EffectStage.GAME.clock();
		// copies taken in the same frame share it
		Map<ResourceLocation, List<Vertex>> mesh = null;
		for (EntityLooks.Shown look : looks) {
			EffectFile.EntityLook layer = look.layer();
			float amount = look.amount();
			if (layer.look() != EffectFile.EntityLook.Look.AFTERIMAGE || amount <= 0 || now - look.copied < layer.every()) continue;
			look.copied = now;
			if (mesh == null) mesh = new LinkedHashMap<>();
			List<Copy> own = copies.stream().filter(copy -> copy.entity == entity).toList();
			if (own.size() == PER_ENTITY) copies.remove(own.getFirst());
			if (copies.size() == IN_WORLD) copies.removeFirst();
			copies.add(new Copy(entity, mesh, Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(),
				entity.getBoundingBox().move(entity.getPosition(partialTick).subtract(entity.position())), layer, amount, now));
		}
		if (mesh == null) return buffers;
		Map<ResourceLocation, List<Vertex>> recorded = mesh;
		return type -> {
			VertexConsumer buffer = buffers.getBuffer(type);
			if (type.format() != DefaultVertexFormat.NEW_ENTITY || type.mode() != VertexFormat.Mode.QUADS) return buffer;
			// energy swirls and the like move their picture around, a copy would show it wrong
			if (type instanceof CompositeRenderTypeAccessor composite
				&& ((CompositeStateAccessor) (Object) composite.ucm$state()).ucm$texturingState() != RenderStateShard.DEFAULT_TEXTURING) return buffer;
			Optional<ResourceLocation> texture = EntityGlows.texture(type);
			if (texture.isEmpty()) return buffer;
			return VertexMultiConsumer.create(new Recorder(recorded.computeIfAbsent(texture.get(), key -> new ArrayList<>())), HitFlash.keep(buffers, type, buffer));
		};
	}

	public static void world(RenderLevelStageEvent event) {
		double now = EffectStage.GAME.clock();
		copies.removeIf(copy -> now - copy.born >= copy.layer.linger());
		if (copies.isEmpty() || !UCMClientConfig.ENTITY_EFFECTS.get()) return;
		Camera camera = event.getCamera();
		Vec3 eye = camera.getPosition();
		MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
		for (Copy copy : copies) {
			// not from inside of it
			if (!camera.isDetached() && copy.box.contains(eye)) continue;
			Vec3 offset = copy.origin.subtract(eye);
			float left = 1 - (float) ((now - copy.born) / copy.layer.linger());
			int color = FastColor.ARGB32.color(Math.round(copy.amount * left * 255), copy.layer.color());
			copy.mesh.forEach((texture, vertices) -> {
				VertexConsumer buffer = buffers.getBuffer(TYPES.apply(texture, copy.layer.blend()));
				for (Vertex vertex : vertices) {
					buffer.addVertex(vertex.x + (float) offset.x, vertex.y + (float) offset.y, vertex.z + (float) offset.z,
						FastColor.ARGB32.multiply(vertex.color, color), vertex.u, vertex.v, OverlayTexture.NO_OVERLAY, vertex.light,
						vertex.normalX, vertex.normalY, vertex.normalZ);
				}
			});
		}
		buffers.endLastBatch();
	}

	static void clear() {
		copies.clear();
	}

	// the shader doesn't cut faint pixels, the fade goes all the way down
	private static RenderType type(ResourceLocation texture, EffectFile.Blend blend) {
		var state = RenderType.CompositeState.builder()
			.setShaderState(RenderStateShard.RENDERTYPE_ENTITY_NO_OUTLINE_SHADER)
			.setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
			.setTransparencyState(blend == EffectFile.Blend.ADD ? RenderStateShard.LIGHTNING_TRANSPARENCY : RenderStateShard.TRANSLUCENT_TRANSPARENCY)
			.setLightmapState(RenderStateShard.LIGHTMAP)
			.setWriteMaskState(RenderStateShard.COLOR_WRITE)
			.setLayeringState(BEHIND)
			.setOutputState(RenderStateShard.PARTICLES_TARGET);
		return RenderType.create("ucm_afterimage", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, state.createCompositeState(false));
	}

	// vertices are relative to the camera at origin
	private record Copy(Entity entity, Map<ResourceLocation, List<Vertex>> mesh, Vec3 origin, AABB box, EffectFile.EntityLook layer,
		float amount, double born) {
	}

	private record Vertex(float x, float y, float z, int color, float u, float v, int light, float normalX, float normalY, float normalZ) {
	}

	private static final class Recorder implements VertexConsumer {
		private final List<Vertex> vertices;
		private float x, y, z, u, v;
		private int color, light;

		private Recorder(List<Vertex> vertices) {
			this.vertices = vertices;
		}

		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			this.x = x;
			this.y = y;
			this.z = z;
			return this;
		}

		@Override
		public VertexConsumer setColor(int red, int green, int blue, int alpha) {
			color = FastColor.ARGB32.color(alpha, red, green, blue);
			return this;
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			this.u = u;
			this.v = v;
			return this;
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			return this;
		}

		@Override
		public VertexConsumer setUv2(int block, int sky) {
			light = block | sky << 16;
			return this;
		}

		// the normal is the last thing a vertex gets
		@Override
		public VertexConsumer setNormal(float normalX, float normalY, float normalZ) {
			vertices.add(new Vertex(x, y, z, color, u, v, light, normalX, normalY, normalZ));
			return this;
		}
	}

	private Afterimages() {
	}
}
