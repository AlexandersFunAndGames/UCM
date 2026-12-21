package com.alexander.ucm;

import com.alexander.ucm.neoforge.client.anim.HeldItem;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class HeldItemTests {
	private static final Matrix4f HAND = new Matrix4f().translate(0.56F, -0.52F, -0.72F).rotateXYZ(0.2F, 1.4F, -0.4F);
	private static final Matrix4f BODY = new Matrix4f().translate(-0.3F, -0.1F, -1.1F).rotateXYZ(1.1F, -0.6F, 2);

	@Test
	void landsOnBothEnds() {
		ends(scaled(HAND, 0.68F), scaled(BODY, 0.85F));
	}

	@Test
	void mirroredItemLandsOnBothEnds() {
		ends(scaled(HAND, -0.68F), scaled(BODY, -0.85F));
	}

	// mirrored in only one of the two views
	@Test
	void mirroredOnceLandsOnBothEnds() {
		ends(scaled(HAND, -0.68F), scaled(BODY, 0.85F));
		ends(scaled(HAND, 0.68F), scaled(BODY, -0.85F));
	}

	private static Matrix4f scaled(Matrix4f matrix, float x) {
		return new Matrix4f(matrix).scale(x, 0.7F, 0.9F);
	}

	private static void ends(Matrix4f hand, Matrix4f body) {
		HeldItem item = new HeldItem();
		Matrix4f last = hand;
		for (int i = 0; i <= 100; i++) {
			Matrix4f now = item.between(hand, body, i / 100F);
			assertTrue(now.equals(last, 0.1F), "jumps at " + i + "\n" + last + now);
			last = now;
		}
		assertTrue(item.between(hand, body, 0).equals(hand, 0.001F), "not in the hand");
		assertTrue(last.equals(body, 0.001F), "not on the body");
	}
}
