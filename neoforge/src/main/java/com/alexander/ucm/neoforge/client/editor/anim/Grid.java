package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

final class Grid {
	private static final RenderType LINES = Highlight.lines("ucm_grid", 1, RenderStateShard.LEQUAL_DEPTH_TEST);
	private static final int X_AXIS = 0xA85458, Z_AXIS = 0x5468A8;
	private static final int MAJOR = 10, PIECES = 8;

	// flat views pass the center as eye, their camera is nowhere real
	static void draw(MultiBufferSource buffers, Vector3f center, Vector3f eye, float zoom) {
		VertexConsumer lines = buffers.getBuffer(LINES);
		float reach = Mth.clamp(zoom * 5, 16, 320);
		float fine = Mth.clamp((30 - zoom) / 18, 0, 1);
		draw(lines, center.x, center.z, eye, zoom, reach, fine, true);
		draw(lines, center.z, center.x, eye, zoom, reach, fine, false);
		if (buffers instanceof MultiBufferSource.BufferSource source) source.endBatch(LINES);
	}

	// across picks the line, along runs down it
	private static void draw(VertexConsumer lines, float across, float along, Vector3f eye, float zoom, float reach, float fine, boolean alongZ) {
		EditorTheme theme = EditorTheme.current();
		for (int at = Mth.ceil(across - reach); at <= across + reach; at++) {
			boolean major = at % MAJOR == 0;
			if (!major && fine == 0) continue;
			int color = at == 0 ? alongZ ? Z_AXIS : X_AXIS : major ? theme.gridMajor : theme.grid;
			float strength = at == 0 ? 0.8F : major ? 1 : 0.8F * fine;
			float off = at - across, half = Mth.sqrt(Math.max(reach * reach - off * off, 0));
			for (int piece = 0; piece < PIECES; piece++) {
				for (int end = 0; end < 2; end++) {
					float run = half * (2F * (piece + end) / PIECES - 1);
					float x = alongZ ? at : along + run, z = alongZ ? along + run : at;
					// gone before the lines end, the eye is at most zoom closer to an end
					float far = Mth.clamp((eye.distance(x, 0, z) - zoom) / Math.max(reach - 2 * zoom, 1), 0, 1);
					float fade = 1 - (float) Mth.smoothstep(far);
					lines.addVertex(x, 0, z)
						.setColor((int) (fade * strength * 255) << 24 | color)
						.setNormal(alongZ ? 0 : 1, 0, alongZ ? 1 : 0);
				}
			}
		}
	}

	private Grid() {
	}
}
