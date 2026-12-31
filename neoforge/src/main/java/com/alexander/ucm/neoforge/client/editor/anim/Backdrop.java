package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.editor.BackdropKind;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

// sky and ground behind the preview, leaves the depth buffer empty so everything else draws on top
final class Backdrop {
	private static final int ZENITH = 0xFF4A74B4, HORIZON = 0xFF9DB6D6, GROUND = 0xFF8A8A8A, LINE = 0xFF303030;
	private static final int REACH = 32, FADE_FROM = 8, STEP = 4, AROUND = 24, UP = 6;
	private static final float SKY = 60, THICK = 0.03F;
	static final RenderType FLAT = RenderType.create("ucm_backdrop", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536,
		RenderType.CompositeState.builder()
			.setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
			.setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
			.setCullState(RenderStateShard.NO_CULL)
			.setWriteMaskState(RenderStateShard.COLOR_WRITE)
			.createCompositeState(false));
	// for ground that is painted over whatever is behind it
	static final RenderType FLOOR = RenderType.create("ucm_backdrop_floor", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536,
		RenderType.CompositeState.builder()
			.setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
			.setCullState(RenderStateShard.NO_CULL)
			.setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
			.setWriteMaskState(RenderStateShard.COLOR_WRITE)
			.createCompositeState(false));
	private static final RenderType TILES = RenderType.create("ucm_backdrop_ground", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1536,
		RenderType.CompositeState.builder()
			.setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
			.setTextureState(new RenderStateShard.TextureStateShard(ResourceLocation.withDefaultNamespace("textures/block/smooth_stone.png"), false, false))
			.setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
			.setCullState(RenderStateShard.NO_CULL)
			.setWriteMaskState(RenderStateShard.COLOR_WRITE)
			.createCompositeState(false));

	// from under the ground it would only be in the way
	static boolean shows(Vector3f eye) {
		return UCMClientConfig.EDITOR_BACKDROP.get() != BackdropKind.NONE && eye.y >= 0;
	}

	static void draw(Vector3f eye, MultiBufferSource.BufferSource buffers) {
		if (!shows(eye)) return;
		BackdropKind kind = UCMClientConfig.EDITOR_BACKDROP.get();
		if (kind == BackdropKind.HILLS) Hills.draw(eye, buffers);
		if (kind != BackdropKind.FLAT) return;
		sky(eye, SKY, ZENITH, HORIZON, buffers.getBuffer(FLAT));
		VertexConsumer tiles = buffers.getBuffer(TILES);
		// the floor grows with a camera high above, or it would end as a small disc
		int grown = Math.max(1, Mth.ceil(eye.y / 4)), reach = REACH * grown, step = STEP * grown;
		// the texture repeats, so one quad covers many blocks
		for (int x = -reach; x < reach; x += step) {
			for (int z = -reach; z < reach; z += step) {
				if (gone(x, z, x + step, z + step, reach)) continue;
				tile(tiles, x, z, 0, 0, reach);
				tile(tiles, x, z + step, 0, step, reach);
				tile(tiles, x + step, z + step, step, step, reach);
				tile(tiles, x + step, z, step, 0, reach);
			}
		}
		VertexConsumer lines = buffers.getBuffer(FLAT);
		// thinner than a pixel from high up, so fewer of them
		int gap = 5 * Math.max(1, Integer.highestOneBit(grown) / 4), most = 30 * grown / gap * gap;
		for (int at = -most; at <= most; at += gap) {
			for (int along = -reach; along < reach; along += step) {
				if (!gone(at - THICK, along, at + THICK, along + step, reach)) line(lines, at - THICK, along, at + THICK, along + step, reach);
				if (!gone(along, at - THICK, along + step, at + THICK, reach)) line(lines, along, at - THICK, along + step, at + THICK, reach);
			}
		}
		buffers.endBatch(TILES);
		buffers.endBatch(FLAT);
	}

	// a dome around the eyes, everything under the horizon stays one color for the ground to fade into
	static void sky(Vector3f eye, float wide, int zenith, int horizon, VertexConsumer quads) {
		for (int ring = -1; ring < UP; ring++) {
			float low = ring < 0 ? -Mth.HALF_PI : ring * Mth.HALF_PI / UP, high = ring < 0 ? 0 : (ring + 1) * Mth.HALF_PI / UP;
			int under = FastColor.ARGB32.lerp(Math.max(ring, 0) / (float) UP, horizon, zenith);
			int over = FastColor.ARGB32.lerp((ring + 1) / (float) UP, horizon, zenith);
			for (int i = 0; i < AROUND; i++) {
				float from = i * Mth.TWO_PI / AROUND, to = (i + 1) * Mth.TWO_PI / AROUND;
				dome(quads, eye, wide, low, from, under);
				dome(quads, eye, wide, low, to, under);
				dome(quads, eye, wide, high, to, over);
				dome(quads, eye, wide, high, from, over);
			}
		}
	}

	private static void dome(VertexConsumer quads, Vector3f eye, float wide, float pitch, float yaw, int color) {
		float flat = wide * Mth.cos(pitch);
		quads.addVertex(eye.x + flat * Mth.cos(yaw), eye.y + wide * Mth.sin(pitch), eye.z + flat * Mth.sin(yaw)).setColor(color);
	}

	private static void tile(VertexConsumer quads, int x, int z, int u, int v, int reach) {
		quads.addVertex(x, 0, z).setUv(u, v).setColor(faded(GROUND, x, z, reach));
	}

	private static void line(VertexConsumer quads, float fromX, float fromZ, float toX, float toZ, int reach) {
		quads.addVertex(fromX, 0, fromZ).setColor(faded(LINE, fromX, fromZ, reach));
		quads.addVertex(fromX, 0, toZ).setColor(faded(LINE, fromX, toZ, reach));
		quads.addVertex(toX, 0, toZ).setColor(faded(LINE, toX, toZ, reach));
		quads.addVertex(toX, 0, fromZ).setColor(faded(LINE, toX, fromZ, reach));
	}

	// all of it is past where the ground has faded out
	private static boolean gone(float fromX, float fromZ, float toX, float toZ, int reach) {
		float x = Math.max(Math.max(fromX, -toX), 0), z = Math.max(Math.max(fromZ, -toZ), 0);
		return x * x + z * z >= reach * reach;
	}

	private static int faded(int color, float x, float z, int reach) {
		float solid = Mth.clamp((reach - Mth.sqrt(x * x + z * z)) / (reach - FADE_FROM * reach / REACH), 0, 1);
		return FastColor.ARGB32.color((int) (255 * solid), color);
	}
}
