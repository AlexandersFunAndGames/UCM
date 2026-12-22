package com.alexander.ucm;

import com.alexander.ucm.editor.anim.BladeAim;
import com.alexander.ucm.editor.anim.BladeAim.Turn;
import com.alexander.ucm.neoforge.client.anim.BladeSampler;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BladeAimTests {
	private static final Vector3f SHOULDER = new Vector3f(-5, 2, 0).div(16);
	private static final Vector3f HAND = new Vector3f(-1 / 16F, 0.625F, -0.125F);
	// an iron sword in the right hand
	private static final Vector3f TIP = new Vector3f(0, 0.073F, -0.842F), EDGE = new Vector3f(0, 0.842F, 0.073F).normalize();
	private static final Matrix4f GRIP = new Matrix4f().translate(HAND), STRETCHED = new Matrix4f().scale(1, 1.2F, 1).translate(HAND);
	private static final Matrix4f MIRRORED = new Matrix4f().scale(-1, 1, 1).mul(BladeSampler.ROOT);
	private static final List<Turn> STARTS = List.of(
		new Turn(new Quaternionf(), new Quaternionf()),
		new Turn(new Quaternionf().rotationZYX(0.4F, -0.7F, -1.6F), new Quaternionf().rotationZYX(-0.5F, 0.3F, 0.6F)),
		// points the blade straight along the arm
		new Turn(new Quaternionf().rotationZYX(0, 0.3F, -1.2F), new Quaternionf().rotationTo(TIP, HAND)));

	private static Vector3f tip(Matrix4f parent, Matrix4f grip, Turn turn) {
		return new Matrix4f(parent).translate(SHOULDER).rotate(turn.arm()).mul(grip).rotate(turn.item()).transformPosition(new Vector3f(TIP));
	}

	@Test
	void theTipGoesWhereItsDragged() {
		List<Vector3f> targets = List.of(new Vector3f(-0.2F, 1.3F, 1.1F), new Vector3f(-0.3F, 2.4F, 0.3F), new Vector3f(0.6F, 1.1F, 0.7F));
		for (Turn start : STARTS) {
			for (Vector3f target : targets) {
				for (Matrix4f grip : List.of(GRIP, STRETCHED)) {
					assertEquals(0, tip(BladeSampler.ROOT, grip, BladeAim.solve(BladeSampler.ROOT, SHOULDER, grip, TIP, start, target)).distance(target), 0.01);
					Vector3f flipped = new Vector3f(-target.x, target.y, target.z);
					assertEquals(0, tip(MIRRORED, grip, BladeAim.solve(MIRRORED, SHOULDER, grip, TIP, start, flipped)).distance(flipped), 0.01);
				}
			}
		}
	}

	@Test
	void tooFarStretchesTowardTheTarget() {
		Vector3f shoulder = BladeSampler.ROOT.transformPosition(new Vector3f(SHOULDER));
		float reach = (HAND.length() + TIP.length()) * 0.9375F;
		for (Turn start : STARTS) {
			for (Vector3f target : List.of(new Vector3f(1, 1.5F, 6), new Vector3f(-4, 5, -1), new Vector3f(0, -3, 0.5F))) {
				Vector3f end = new Vector3f(target).sub(shoulder).normalize(reach).add(shoulder);
				assertEquals(0, tip(BladeSampler.ROOT, GRIP, BladeAim.solve(BladeSampler.ROOT, SHOULDER, GRIP, TIP, start, target)).distance(end), 0.01);
			}
		}
	}

	@Test
	void theEdgeLeadsTheWay() {
		Quaternionf item = new Quaternionf().rotationZYX(-0.5F, 0.3F, 0.6F);
		Vector3f tip = item.transform(new Vector3f(TIP)), blade = new Vector3f(tip).normalize();
		for (int degrees = -160; degrees < 180; degrees += 20) {
			// the movement also has a part along the blade
			Vector3f across = item.transform(new Vector3f(EDGE)).rotateAxis((float) Math.toRadians(degrees), blade.x, blade.y, blade.z);
			float roll = BladeAim.roll(item, TIP, EDGE, new Vector3f(across).mul(0.1F).add(new Vector3f(blade).mul(0.04F)));
			Quaternionf rolled = new Quaternionf(item).rotateAxis(roll, new Vector3f(TIP).normalize());
			// past 90 degrees the other side of the blade is closer
			assertEquals(Math.abs(degrees) < 90 ? 1 : -1, rolled.transform(new Vector3f(EDGE)).dot(across), 0.001);
			assertEquals(0, rolled.transform(new Vector3f(TIP)).distance(tip), 0.001);
		}
		assertTrue(Float.isNaN(BladeAim.roll(item, TIP, EDGE, new Vector3f())));
	}

	@Test
	void anArcIsEvenAndFlat() {
		Vector3f from = new Vector3f(-1.6F, -0.7F, 0.4F), to = new Vector3f(-0.8F, 1.1F, -0.9F);
		List<Vector3f> arc = new ArrayList<>(BladeAim.arc(from, to, 5));
		arc.add(0, from);
		arc.add(to);
		assertEquals(7, arc.size());
		List<Quaternionf> turns = arc.stream().map(angles -> new Quaternionf().rotationZYX(angles.z, angles.y, angles.x)).toList();
		List<Vector3f> path = new ArrayList<>();
		for (int i = 0; i < 7; i++) {
			path.add(tip(BladeSampler.ROOT, GRIP, new Turn(turns.get(i), STARTS.get(1).item())));
			if (i > 0) assertEquals(angle(turns.getFirst(), turns.getLast()) / 6, angle(turns.get(i - 1), turns.get(i)), 0.002);
		}
		Vector3f start = path.get(0);
		Vector3f normal = new Vector3f(path.get(3)).sub(start).cross(new Vector3f(path.get(6)).sub(start)).normalize();
		for (Vector3f point : path) assertTrue(Math.abs(new Vector3f(point).sub(start).dot(normal)) < 0.001, "off the plane at " + point);
	}

	private static float angle(Quaternionf a, Quaternionf b) {
		return 2 * (float) Math.acos(Math.min(1, Math.abs(a.dot(b))));
	}
}
