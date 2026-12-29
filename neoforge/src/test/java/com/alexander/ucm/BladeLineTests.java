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

	@Test
	void theTrailStartsAtTheOutlineItMovesAwayFrom() {
		float half = 1.5F / 16;
		List<Vector3f> corners = diagonal();
		BladeSampler.Line line = BladeSampler.line(corners, new Vector3f(-0.2F, -0.2F, 0), new Vector3f(0.82F, 0.57F, 0));

		// up and left, so the lower right outline trails
		BladeSampler.Line edge = edge(corners, line, new Vector3f(-1, 1, 0).normalize());
		assertEquals(half, off(edge.base()), 0.001);
		assertEquals(half, off(edge.tip()), 0.001);
		// a pixel of slack along the blade
		assertEquals(0, edge.tip().distance(line.tip()), half + 0.02);
		assertEquals(half, edge.base().distance(line.base()), 0.005);
		edge = edge(corners, line, new Vector3f(1, -1, 0).normalize());
		assertEquals(-half, off(edge.base()), 0.001);
		assertEquals(-half, off(edge.tip()), 0.001);

		for (Vector3f still : List.of(new Vector3f(1, 1, 0).normalize(), new Vector3f())) {
			edge = edge(corners, line, still);
			assertEquals(0, edge.base().distance(line.base()), 0.001);
			assertEquals(0, edge.tip().distance(line.tip()), 0.001);
		}
		// 45 percent sideways is half way between a thrust and a sideways swing
		float across = 0.45F, along = (float) Math.sqrt(1 - across * across);
		edge = edge(corners, line, new Vector3f(along + across, along - across, 0).normalize());
		assertEquals(-half / 2, off(edge.base()), 0.01);
	}

	@Test
	void flatOnItDoesNotJumpAcrossTheBlade() {
		List<Vector3f> corners = diagonal();
		BladeSampler.Line line = BladeSampler.line(corners, new Vector3f(-0.2F, -0.2F, 0), new Vector3f(0.82F, 0.57F, 0));
		Vector3f one = edge(corners, line, new Vector3f(0.05F, -0.05F, 1).normalize()).base();
		Vector3f other = edge(corners, line, new Vector3f(-0.05F, 0.05F, 1).normalize()).base();
		assertEquals(0, one.distance(other), 0.5 / 16);
	}

	@Test
	void theBaseOfABoxModelIsOnItsSide() {
		List<Vector3f> corners = new ArrayList<>();
		box(corners, -2, 0, 2, 12);
		box(corners, -0.5F, 12, 0.5F, 14);
		BladeSampler.Line line = BladeSampler.line(corners, new Vector3f(), new Vector3f(0, 1, 0));
		BladeSampler.Line edge = edge(corners, line, new Vector3f(1, 0, 0));
		assertEquals(-2F / 16, edge.base().x, 0.1 / 16);
		// the shoulder, from the point the ribbon would cut across the blade
		assertEquals(-2F / 16, edge.tip().x, 0.1 / 16);
	}

	@Test
	void theBaseSkipsTheNotchesOfADiagonalSprite() {
		List<Vector3f> corners = new ArrayList<>();
		for (int i = -8; i < 7; i++) {
			box(corners, i, i, i + 1, i + 1);
			box(corners, i + 1, i, i + 2, i + 1);
			box(corners, i, i + 1, i + 1, i + 2);
		}
		for (float grip = -4; grip < -2; grip += 0.25F) {
			BladeSampler.Line line = BladeSampler.line(corners, new Vector3f(grip, grip, 0).div(16), new Vector3f(1, 1, 0).normalize());
			assertEquals(Math.sqrt(2) / 16, off(edge(corners, line, new Vector3f(-1, 1, 0).normalize()).base()), 0.3 / 16);
		}
	}

	@Test
	void firstPersonGoesByTheOutlineYouSee() {
		List<Vector3f> corners = diagonal();
		BladeSampler.Line line = BladeSampler.line(corners, new Vector3f(-0.2F, -0.2F, 0), new Vector3f(0.82F, 0.57F, 0));
		// flat on, but from this corner of the eye it slides to the lower right, or back
		Vector3f eye = new Vector3f(-1, 1, 1);
		for (int way : new int[] {1, -1}) {
			BladeSampler.Line edge = edge(corners, line, BladeSampler.seen(new Vector3f(0, 0, way), line, eye));
			assertEquals(way * -1.5 / 16, off(edge.base()), 0.1 / 16);
			assertEquals(way * -1.5 / 16, off(edge.tip()), 0.1 / 16);
		}
		assertEquals(0, BladeSampler.seen(new Vector3f(1, 1, 0).normalize(), line, eye).length(), 0.001);
	}

	@Test
	void theBaseStaysOffTheCrossguard() {
		List<Vector3f> corners = new ArrayList<>();
		for (int y = 0; y < 20; y++) {
			for (int x = 0; x < 3; x++) box(corners, x - 1.5F, y, x - 0.5F, y + 1);
		}
		// the base is 6 pixels up
		for (int x = 0; x < 3; x++) {
			box(corners, -4.5F + x, 4, -3.5F + x, 5);
			box(corners, 1.5F + x, 4, 2.5F + x, 5);
		}
		BladeSampler.Line line = BladeSampler.line(corners, new Vector3f(), new Vector3f(0, 1, 0));
		Vector3f base = edge(corners, line, new Vector3f(1, 0, 0)).base();
		assertEquals(-1.5F / 16, base.x, 0.001);
		assertEquals(line.base().y, base.y, 0.001);
	}

	private static BladeSampler.Line edge(List<Vector3f> corners, BladeSampler.Line line, Vector3f motion) {
		return BladeSampler.edge(BladeSampler.ends(corners, line), line, motion);
	}

	// a diagonal blade 3 pixels wide
	private static List<Vector3f> diagonal() {
		List<Vector3f> corners = new ArrayList<>();
		float wide = 1.5F / 16 / (float) Math.sqrt(2);
		for (int i = 0; i < 18; i++) {
			float at = -0.45F + i * 0.05F, next = at + 0.05F;
			for (float side : new float[] {-wide, 0}) {
				for (float z : new float[] {1 / 32F, -1 / 32F}) {
					corners.add(new Vector3f(at - side, at + side, z));
					corners.add(new Vector3f(next - side, next + side, z));
					corners.add(new Vector3f(next - side - wide, next + side + wide, z));
					corners.add(new Vector3f(at - side - wide, at + side + wide, z));
				}
			}
		}
		return corners;
	}

	// in pixels, a pixel thick, four corners a face like a baked quad
	private static void box(List<Vector3f> corners, float x0, float y0, float x1, float y1) {
		int[][] faces = {
			{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}
		};
		for (int[] face : faces) {
			for (int i : face) {
				corners.add(new Vector3f((i & 1) == 0 ? x0 : x1, (i & 2) == 0 ? y0 : y1, (i & 4) == 0 ? -0.5F : 0.5F).div(16));
			}
		}
	}

	// how far to the lower right of the diagonal
	private static float off(Vector3f point) {
		return (point.x - point.y) / (float) Math.sqrt(2);
	}
}
