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
	private static final int X_AXIS = 0xE06A6A, Z_AXIS = 0x6A8AE0;
	private static final int MAJOR = 10, PIECES = 8;

	static void draw(MultiBufferSource buffers, Vector3f center, float zoom) {
		VertexConsumer lines = buffers.getBuffer(LINES);
		float reach = Mth.clamp(zoom * 5, 16, 320);
		float fine = Mth.clamp((30 - zoom) / 18, 0, 1);
		draw(lines, center.x, center.z, reach, fine, true);
		draw(lines, center.z, center.x, reach, fine, false);
		if (buffers instanceof MultiBufferSource.BufferSource source) source.endBatch(LINES);
	}

	// across picks the line, along runs down it
	private static void draw(VertexConsumer lines, float across, float along, float reach, float fine, boolean alongZ) {
		EditorTheme theme = EditorTheme.current();
		for (int at = Mth.ceil(across - reach); at <= across + reach; at++) {
			boolean major = at % MAJOR == 0;
			if (!major && fine == 0) continue;
			int color = at == 0 ? alongZ ? Z_AXIS : X_AXIS : major ? theme.gridMajor : theme.grid;
			float strength = major ? 0.9F : 0.6F * fine;
			float off = at - across, half = Mth.sqrt(Math.max(reach * reach - off * off, 0));
			for (int piece = 0; piece < PIECES; piece++) {
				for (int end = 0; end < 2; end++) {
					float run = half * (2F * (piece + end) / PIECES - 1);
					float fade = Mth.clamp((reach - Mth.sqrt(off * off + run * run)) * 1.5F / reach, 0, 1);
					lines.addVertex(alongZ ? at : along + run, 0, alongZ ? along + run : at)
						.setColor((int) (fade * strength * 255) << 24 | color)
						.setNormal(alongZ ? 0 : 1, 0, alongZ ? 1 : 0);
				}
			}
		}
	}

	private Grid() {
	}
}
