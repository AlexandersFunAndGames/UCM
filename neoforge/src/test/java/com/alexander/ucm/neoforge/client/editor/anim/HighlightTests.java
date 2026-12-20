package com.alexander.ucm.neoforge.client.editor.anim;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HighlightTests {
	// NeoForge's obj loader makes quads out of triangles like these
	@Test
	void triangles() {
		Vector3f a = new Vector3f(), b = new Vector3f(1, 0, 0), c = new Vector3f(1, 1, 0), d = new Vector3f(0, 1, 0);
		assertEquals(3 * 2, Highlight.edges(List.of(a, b, c, c)).size());
		assertEquals(4 * 2, Highlight.edges(List.of(a, b, c, c, a, c, d, d)).size());
	}

	@Test
	void loneSquares() {
		List<Vector3f> corners = new ArrayList<>();
		// two quads that share an edge and one loose one, like a goat's goatee
		for (float[] quad : new float[][] {{0, 0, 0, 1, 0, 0, 1, 1, 0, 0, 1, 0}, {0, 0, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1}, {5, 0, 0, 6, 0, 0, 6, 1, 0, 5, 1, 0}}) {
			for (int i = 0; i < 12; i += 3) corners.add(new Vector3f(quad[i], quad[i + 1], quad[i + 2]));
		}
		assertEquals(11 * 2, Highlight.edges(corners).size());
	}

	@Test
	void gap() {
		List<Vector3f> corners = new ArrayList<>();
		for (float x : new float[] {0, 2}) {
			corners.addAll(List.of(new Vector3f(x, 0, 0), new Vector3f(x + 1, 0, 0), new Vector3f(x + 1, 1, 0), new Vector3f(x, 1, 0)));
		}
		assertEquals(8 * 2, Highlight.edges(corners).size());
	}
}
