package com.alexander.ucm.neoforge.client.editor.anim;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HighlightTests {
	@Test
	void triangles() {
		Vector3f a = new Vector3f(), b = new Vector3f(1, 0, 0), c = new Vector3f(1, 1, 0), d = new Vector3f(0, 1, 0);
		assertEquals(3 * 2, Highlight.edges(List.of(a, b, c, c), false).size());
		assertEquals(4 * 2, Highlight.edges(List.of(a, b, c, c, a, c, d, d), true).size());
	}

	@Test
	void loneSquares() {
		List<Vector3f> corners = new ArrayList<>();
		for (float[] quad : new float[][] {{0, 0, 0, 1, 0, 0, 1, 1, 0, 0, 1, 0}, {0, 0, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1}, {5, 0, 0, 6, 0, 0, 6, 1, 0, 5, 1, 0}}) {
			for (int i = 0; i < 12; i += 3) corners.add(new Vector3f(quad[i], quad[i + 1], quad[i + 2]));
		}
		assertEquals(11 * 2, Highlight.edges(corners, false).size());
		assertEquals(7 * 2, Highlight.edges(corners, true).size());
	}
}
