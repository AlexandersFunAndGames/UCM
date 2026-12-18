package com.alexander.ucm;

import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HitTests {
	private static final Vec3 EYE = new Vec3(0, 1.6, 0);
	private static final AABB SELF = entity(0, 0);

	private static AABB entity(double x, double z) {
		return new AABB(x - 0.3, 0, z - 0.3, x + 0.3, 1.8, z + 0.3);
	}

	private static Move.Hit hit(Move.Shape shape, float range, float angle, Vec3 size) {
		return new Move.Hit(shape, range, angle, size, 1, 1, 0, false, false);
	}

	private static boolean inside(Move.Hit hit, float yaw, AABB box) {
		return Hits.inside(hit, EYE, yaw, SELF, box);
	}

	@Test
	void sphereUsesTheClosestPoint() {
		Move.Hit sphere = hit(Move.Shape.SPHERE, 2, 0, Vec3.ZERO);
		assertTrue(inside(sphere, 0, entity(0, 2.2)));
		assertTrue(inside(sphere, 180, entity(0, 2.2)));
		assertFalse(inside(sphere, 0, entity(0, 2.4)));
	}

	@Test
	void arcFollowsYawAndAngle() {
		Move.Hit arc = hit(Move.Shape.ARC, 3, 90, Vec3.ZERO);
		assertTrue(inside(arc, 0, entity(0, 2)));
		assertTrue(inside(arc, 0, entity(0, 3.2)));
		assertFalse(inside(arc, 0, entity(0, 3.4)));
		assertFalse(inside(arc, 0, entity(0, -2)));
		assertFalse(inside(arc, 0, entity(2, 1)));
		assertTrue(inside(arc, 90, entity(-2, 0)));
		assertTrue(inside(arc, -90, entity(2, 0)));
		assertTrue(inside(hit(Move.Shape.ARC, 3, 360, Vec3.ZERO), 0, entity(0, -2)));
	}

	@Test
	void arcCatchesBoxesAcrossItsEdge() {
		Move.Hit arc = hit(Move.Shape.ARC, 3, 90, Vec3.ZERO);
		assertTrue(inside(arc, 0, entity(-1.5, 1.2)));
		assertTrue(inside(arc, 0, entity(1.5, 1.2)));
	}

	@Test
	void arcIsAsTallAsTheAttacker() {
		Move.Hit arc = hit(Move.Shape.ARC, 3, 90, Vec3.ZERO);
		assertFalse(inside(arc, 0, entity(0, 2).move(0, 2, 0)));
		assertTrue(inside(arc, 0, entity(0, 2).move(0, 1.5, 0)));
	}

	@Test
	void boxReachesForwardAlongYaw() {
		Move.Hit box = hit(Move.Shape.BOX, 0, 0, new Vec3(1, 2, 4));
		assertTrue(inside(box, 0, entity(0, 3.5)));
		assertFalse(inside(box, 0, entity(0, 4.5)));
		assertFalse(inside(box, 0, entity(1, 2)));
		assertFalse(inside(box, 0, entity(0, -1)));
		assertTrue(inside(box, 90, entity(-3, 0)));
		assertTrue(inside(box, 45, entity(-2, 2)));
		assertFalse(inside(box, 45, entity(2, 2)));
		assertFalse(inside(box, 0, entity(0, 2).move(0, 3, 0)));
	}
}
