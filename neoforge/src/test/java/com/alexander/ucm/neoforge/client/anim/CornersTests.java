package com.alexander.ucm.neoforge.client.anim;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CornersTests {
	private static final Vector3f[] ROW = {new Vector3f(), new Vector3f(3, 0, 0), new Vector3f(3, 1, 0), new Vector3f(0, 1, 0)};

	@Test
	void gap() {
		List<Vector3f> pixels = Corners.split(ROW, new float[] {0, 3, 3, 0}, new float[] {0, 0, 1, 1}, (x, y) -> x != 1);
		assertEquals(2 * 4, pixels.size());
		assertEquals(new Vector3f(0, 0, 0), pixels.get(0));
		assertEquals(new Vector3f(1, 1, 0), pixels.get(2));
		assertEquals(new Vector3f(2, 0, 0), pixels.get(4));
		assertEquals(new Vector3f(2, 1, 0), pixels.get(7));
	}

	@Test
	void solid() {
		assertEquals(3 * 4, Corners.split(ROW, new float[] {0, 3, 3, 0}, new float[] {0, 0, 1, 1}, (x, y) -> true).size());
	}

	// the model baker shrinks the uvs a little
	@Test
	void shrunk() {
		List<Vector3f> pixels = Corners.split(ROW, new float[] {0.02F, 2.98F, 2.98F, 0.02F}, new float[] {0.02F, 0.02F, 0.98F, 0.98F}, (x, y) -> x == 2);
		assertEquals(4, pixels.size());
		assertEquals(new Vector3f(2, 0, 0), pixels.getFirst());
	}

	// NeoForge puts a pixel border at 13 and 2 here
	@Test
	void movedSide() {
		Vector3f corner = new Vector3f(13.02F / 16, 1.98F / 16, 7.5F / 16);
		Corners.snap(corner, 16, 16);
		assertEquals(new Vector3f(13F / 16, 2F / 16, 7.5F / 16), corner);
	}

	@Test
	void offGrid() {
		assertEquals(List.of(ROW), Corners.split(ROW, new float[] {0.5F, 2.5F, 2.5F, 0.5F}, new float[] {0, 0, 1, 1}, (x, y) -> false));
	}
}
