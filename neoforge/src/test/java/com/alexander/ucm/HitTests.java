package com.alexander.ucm;

import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HitTests {
	private static final Vec3 EYE = new Vec3(0, 1.6, 0);
	private static final AABB SELF = entity(0, 0);

	private static AABB entity(double x, double z) {
		return new AABB(x - 0.3, 0, z - 0.3, x + 0.3, 1.8, z + 0.3);
	}

	private static Move.Area hit(Move.Shape shape, float range, float angle, Vec3 size) {
		return new Move.Area(shape, range, angle, size, Vec3.ZERO, 0, 0);
	}

	private static Move.Area box(Vec3 offset, float yaw) {
		return new Move.Area(Move.Shape.BOX, 0, 90, new Vec3(0.2, 1, 3), offset, yaw, 0);
	}

	private static Move.Hit hit(Move.Area area, Move.Key... keys) {
		return new Move.Hit(InteractionHand.MAIN_HAND, area, List.of(keys), 1, 1, 1, 0, false, false, null, 0, 1, null, null, null);
	}

	private static boolean passes(List<Move.Area> path, AABB box) {
		return path.stream().anyMatch(area -> inside(area, 0, box));
	}

	private static boolean inside(Move.Area hit, float yaw, AABB box) {
		return Hits.inside(hit, EYE, yaw, SELF, box);
	}

	@Test
	void sphereUsesTheClosestPoint() {
		Move.Area sphere = hit(Move.Shape.SPHERE, 2, 0, Vec3.ZERO);
		assertTrue(inside(sphere, 0, entity(0, 2.2)));
		assertTrue(inside(sphere, 180, entity(0, 2.2)));
		assertFalse(inside(sphere, 0, entity(0, 2.4)));
	}

	@Test
	void arcFollowsYawAndAngle() {
		Move.Area arc = hit(Move.Shape.ARC, 3, 90, Vec3.ZERO);
		assertTrue(inside(arc, 0, entity(0, 2)));
		assertTrue(inside(arc, 0, entity(0, 3.2)));
		assertFalse(inside(arc, 0, entity(0, 3.4)));
		assertFalse(inside(arc, 0, entity(0, -2)));
		assertFalse(inside(arc, 0, entity(2, 1)));
		assertTrue(inside(arc, 90, entity(-2, 0)));
		assertTrue(inside(arc, -90, entity(2, 0)));
		assertTrue(inside(hit(Move.Shape.ARC, 3, 360, Vec3.ZERO), 0, entity(0, -2)));
	}

	// the closest point is outside the arc but the box still reaches into it
	@Test
	void arcCatchesBoxesAcrossItsEdge() {
		Move.Area arc = hit(Move.Shape.ARC, 3, 90, Vec3.ZERO);
		assertTrue(inside(arc, 0, entity(-1.5, 1.2)));
		assertTrue(inside(arc, 0, entity(1.5, 1.2)));
	}

	@Test
	void arcIsAsTallAsTheAttacker() {
		Move.Area arc = hit(Move.Shape.ARC, 3, 90, Vec3.ZERO);
		assertFalse(inside(arc, 0, entity(0, 2).move(0, 2, 0)));
		assertTrue(inside(arc, 0, entity(0, 2).move(0, 1.5, 0)));
	}

	@Test
	void boxReachesForwardAlongYaw() {
		Move.Area box = hit(Move.Shape.BOX, 0, 0, new Vec3(1, 2, 4));
		assertTrue(inside(box, 0, entity(0, 3.5)));
		assertFalse(inside(box, 0, entity(0, 4.5)));
		assertFalse(inside(box, 0, entity(1, 2)));
		assertFalse(inside(box, 0, entity(0, -1)));
		assertTrue(inside(box, 90, entity(-3, 0)));
		assertTrue(inside(box, 45, entity(-2, 2)));
		assertFalse(inside(box, 45, entity(2, 2)));
		assertFalse(inside(box, 0, entity(0, 2).move(0, 3, 0)));
	}

	// right is -x when looking along +z
	@Test
	void offsetAndYawComeOnTopOfTheLook() {
		Move.Area right = box(new Vec3(1, 0, 2), 0);
		assertTrue(inside(right, 0, entity(-2, 2)));
		assertFalse(inside(right, 0, entity(2, 2)));
		assertTrue(inside(right, 90, entity(-2, -2)));
		assertTrue(inside(box(Vec3.ZERO, 90), 0, entity(-2, 0)));
		assertFalse(inside(box(Vec3.ZERO, 90), 0, entity(0, 2)));
		assertFalse(inside(box(new Vec3(0, 3, 0), 0), 0, entity(0, 2)));
		Move.Area high = new Move.Area(Move.Shape.ARC, 3, 90, Vec3.ZERO, new Vec3(0, 2, 0), 0, 0);
		assertFalse(inside(high, 0, entity(0, 2)));
		assertTrue(inside(high, 0, entity(0, 2).move(0, 2.5, 0)));
	}

	@Test
	void keysBlendAndHoldAtTheEnds() {
		Move.Hit hit = hit(box(Vec3.ZERO, 0), new Move.Key(0.25F, box(Vec3.ZERO, -80)), new Move.Key(0.75F, box(new Vec3(2, 0, 0), 80)));
		assertEquals(-80, hit.at(0).yaw());
		assertEquals(0, hit.at(0.5F).yaw());
		assertEquals(new Vec3(1, 0, 0), hit.at(0.5F).offset());
		assertEquals(80, hit.at(1).yaw());
		assertEquals(40, hit(box(Vec3.ZERO, 40)).at(0.5F).yaw());
	}

	@Test
	void fastSwingsSkipNobody() {
		Move.Hit hit = hit(box(Vec3.ZERO, 0), new Move.Key(0, box(Vec3.ZERO, -90)), new Move.Key(1, box(Vec3.ZERO, 90)));
		List<Move.Area> first = hit.path(0, 0.5F), second = hit.path(0.5F, 1);
		for (int yaw = -90; yaw <= 90; yaw += 5) {
			double angle = Math.toRadians(yaw);
			AABB target = entity(-Math.sin(angle) * 2.5, Math.cos(angle) * 2.5);
			assertTrue(passes(yaw <= 0 ? first : second, target), "missed at " + yaw);
		}
		assertFalse(passes(first, entity(-2.5, 0)));
		assertFalse(passes(second, entity(2.5, 0)));
		assertFalse(passes(hit.path(0, 1), entity(0, -2)));
	}

	@Test
	void pathGoesThroughTheKeys() {
		Move.Hit hit = hit(box(Vec3.ZERO, 0), new Move.Key(0, box(Vec3.ZERO, 0)), new Move.Key(0.5F, box(new Vec3(5, 0, 0), 0)), new Move.Key(1, box(Vec3.ZERO, 0)));
		assertTrue(passes(hit.path(0, 1), entity(0, 7.5)));
	}

	@Test
	void theLastKeyIsAsTallAsItSays() {
		Move.Area low = hit(Move.Shape.ARC, 3, 90, Vec3.ZERO), high = new Move.Area(Move.Shape.ARC, 3, 90, Vec3.ZERO, Vec3.ZERO, 0, 4);
		assertTrue(passes(hit(low, new Move.Key(0, low), new Move.Key(1, high)).path(0, 1), entity(0, 2).move(0, 3, 0)));
	}
}
