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

	@Test
	void mirroredOnceLandsOnBothEnds() {
		ends(scaled(HAND, -0.68F), scaled(BODY, 0.85F));
		ends(scaled(HAND, 0.68F), scaled(BODY, -0.85F));
	}

	@Test
	void sameEndsStayPut() {
		// whether a turn times its own inverse is exactly 1 depends on rounding, one pose proves nothing
		for (int i = 0; i < 1000; i++) {
			Matrix4f pose = new Matrix4f(HAND).rotateXYZ(i * 0.01F, i * 0.02F, i * 0.03F);
			Matrix4f now = new HeldItem().between(pose, pose, 1);
			assertTrue(now.equals(pose, 0.001F), "moved at " + i + "\n" + pose + now);
		}
	}

	@Test
	void unevenlyScaledBonesReachBothEnds() {
		ends(new Matrix4f(HAND).scale(1, 1.6F, 0.7F).rotateXYZ(0.5F, 0.9F, 0.2F).scale(0.8F, 1.3F, 1), BODY);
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
