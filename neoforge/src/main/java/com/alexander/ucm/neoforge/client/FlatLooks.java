package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.EffectLife;
import com.alexander.ucm.effect.WorldShapes;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

// the world looks that are flat quads, drawn with the trail shader
final class FlatLooks {
	static int light(EffectFile.World layer, Vec3 at) {
		return layer.glow() ? LightTexture.FULL_BRIGHT : LevelRenderer.getLightColor(Minecraft.getInstance().level, BlockPos.containing(at));
	}

	static void vertex(VertexConsumer buffer, Vec3 pos, float u, float v, int color, int light) {
		buffer.addVertex((float) pos.x, (float) pos.y, (float) pos.z).setColor(color).setUv(u, v).setLight(light);
	}

	static final class Ring extends WorldEffects.Shown {
		private static final double LIFT = 0.02;
		private final Vec3 center;
		// null faces the camera
		@Nullable
		private final Vec3 normal;
		private final Vec3 lit;
		private final int segments;
		private int light;

		Ring(EffectFile.World layer, boolean held, int age, Vec3 at, @Nullable WorldShapes.Surface surface) {
			super(layer, held, age);
			if (layer.facesCamera()) {
				center = at;
				normal = null;
				lit = at;
			} else {
				normal = surface == null ? new Vec3(0, 1, 0) : surface.normal().normalize();
				center = surface == null ? at : onSnow(surface.point(), normal).add(normal.scale(LIFT));
				lit = center.add(normal.scale(0.5));
			}
			segments = Mth.clamp(Mth.ceil(Math.max(layer.from(), layer.to()) * 8), 32, 160);
		}

		// a snow layer has no collision but is drawn on top of the ground
		private static Vec3 onSnow(Vec3 point, Vec3 normal) {
			ClientLevel level = Minecraft.getInstance().level;
			BlockPos pos = BlockPos.containing(point);
			BlockState state = level.getBlockState(pos);
			if (normal.y < 0.99 || !state.is(Blocks.SNOW)) return point;
			return new Vec3(point.x, pos.getY() + state.getShape(level, pos).max(Direction.Axis.Y), point.z);
		}

		@Override
		void apply() {
			light = light(layer, lit);
		}

		@Override
		void draw(Vec3 camera, MultiBufferSource.BufferSource buffers) {
			float outer = WorldShapes.ringRadius(layer.from(), layer.to(), seconds(), layer.fadeIn() + layer.length() + layer.fadeOut());
			float inner = outer - WorldShapes.ringBand(layer.width(), outer);
			Vec3 right, up;
			if (normal == null) {
				Camera view = Minecraft.getInstance().gameRenderer.getMainCamera();
				right = new Vec3(view.getLeftVector()).reverse();
				up = new Vec3(view.getUpVector());
			} else {
				right = Math.abs(normal.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0).cross(normal).normalize();
				up = normal.cross(right);
			}
			RenderType type = Trails.flat(layer.texture(), layer.blend());
			VertexConsumer buffer = buffers.getBuffer(type);
			int color = FastColor.ARGB32.color((int) (amount() * 255), layer.color());
			Vec3 middle = center.subtract(camera), from = right;
			for (int i = 1; i <= segments; i++) {
				float angle = Mth.TWO_PI * i / segments;
				Vec3 to = right.scale(Mth.cos(angle)).add(up.scale(Mth.sin(angle)));
				float u = (float) (i - 1) / segments, next = (float) i / segments;
				vertex(buffer, middle.add(from.scale(outer)), u, 0, color, light);
				vertex(buffer, middle.add(to.scale(outer)), next, 0, color, light);
				vertex(buffer, middle.add(to.scale(inner)), next, 1, color, light);
				vertex(buffer, middle.add(from.scale(inner)), u, 1, color, light);
				from = to;
			}
			buffers.endBatch(type);
		}
	}

	static final class Decal extends WorldEffects.Shown {
		private final ResourceLocation image;
		private final WorldShapes.Surface surface;
		private final Direction face;
		private final float degrees;
		private List<WorldShapes.Piece> pieces;
		private int applied, light;

		// null without its texture
		@Nullable
		static Decal of(EffectFile.World layer, boolean held, int age, WorldShapes.Surface surface, EffectLife life) {
			ResourceLocation image = layer.texture().withPath(path -> "textures/decals/" + path + ".png");
			if (Minecraft.getInstance().getResourceManager().getResource(image).isEmpty()) return null;
			return new Decal(layer, held, age, surface, image, life);
		}

		private Decal(EffectFile.World layer, boolean held, int age, WorldShapes.Surface surface, ResourceLocation image, EffectLife life) {
			super(layer, held, age);
			this.surface = surface;
			this.image = image;
			face = Direction.getNearest(surface.normal().x, surface.normal().y, surface.normal().z);
			degrees = switch (layer.spin()) {
				case FIXED -> layer.degrees();
				case RANDOM -> Minecraft.getInstance().level.random.nextFloat() * 360;
				case SWING -> WorldShapes.swingTurn(face, life.direction());
			};
		}

		// cut again every second, blocks under it may be gone
		@Override
		void apply() {
			light = light(layer, surface.point().add(surface.normal().normalize().scale(0.5)));
			if (applied++ % 20 != 0) return;
			ClientLevel level = Minecraft.getInstance().level;
			pieces = !BlockLooks.onBlockEdge(surface, face) ? List.of()
				: WorldShapes.decal(surface.point(), face, layer.size(), degrees,
					pos -> BlockLooks.bare(level, pos, face) && !(face == Direction.UP && level.getBlockState(pos.above()).is(Blocks.SNOW)));
		}

		@Override
		void draw(Vec3 camera, MultiBufferSource.BufferSource buffers) {
			RenderType type = Trails.image(image, layer.blend());
			VertexConsumer buffer = buffers.getBuffer(type);
			int color = FastColor.ARGB32.color((int) (amount() * 255), layer.color());
			for (WorldShapes.Piece piece : pieces) {
				for (WorldShapes.Corner corner : List.of(piece.a(), piece.b(), piece.c(), piece.d())) {
					vertex(buffer, corner.pos().subtract(camera), corner.u(), corner.v(), color, light);
				}
			}
			buffers.endBatch(type);
		}
	}

	private FlatLooks() {
	}
}
