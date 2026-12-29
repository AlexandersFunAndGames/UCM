package com.alexander.ucm;

import com.alexander.ucm.neoforge.client.anim.BladeSampler;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BladeLineTests {
	@Test
	void aDiagonalSpriteEndsAtTheFarCorner() {
		List<Vector3f> corners = new ArrayList<>();
		for (int i = 0; i <= 9; i++) {
			float at = -0.45F + i * 0.1F;
			for (float wide : new float[] {-0.06F, 0, 0.06F}) {
				corners.add(new Vector3f(at - wide, at + wide, 1 / 32F));
				corners.add(new Vector3f(at - wide, at + wide, -1 / 32F));
			}
		}
		Vector3f grip = new Vector3f(-0.2F, -0.2F, 0);
		BladeSampler.Line line = BladeSampler.line(corners, grip, new Vector3f(0.82F, 0.57F, 0));
		assertEquals(0, line.tip().distance(0.45F, 0.45F, 0), 0.001);
		assertEquals(0, line.base().distance(new Vector3f(grip).lerp(line.tip(), 0.3F)), 0.001);
	}

	@Test
	void theLongestProngIsTheTip() {
		List<Vector3f> corners = new ArrayList<>();
		for (float prong : new float[] {-0.1875F, 0, 0.1875F}) {
			float end = prong == 0 ? 0.425F : 0.3F;
			for (float x : new float[] {prong - 1 / 32F, prong + 1 / 32F}) {
				corners.add(new Vector3f(x, 0, 0));
				corners.add(new Vector3f(x, end, 0));
			}
		}
		BladeSampler.Line line = BladeSampler.line(corners, new Vector3f(0, -0.4F, 0), new Vector3f(0, 1, 0));
		assertEquals(0, line.tip().distance(0, 0.425F, 0), 0.001);
	}

	@Test
	void theTipIsAheadOfTheHand() {
		List<Vector3f> corners = new ArrayList<>();
		for (float x : new float[] {-1 / 32F, 1 / 32F}) {
			corners.add(new Vector3f(x, -0.25F, 0));
			corners.add(new Vector3f(x, -2.19F, 0));
		}
		BladeSampler.Line line = BladeSampler.line(corners, new Vector3f(0, -1.06F, 0), new Vector3f(0, 1, 0));
		assertEquals(0, line.tip().distance(0, -0.25F, 0), 0.001);
	}
}
