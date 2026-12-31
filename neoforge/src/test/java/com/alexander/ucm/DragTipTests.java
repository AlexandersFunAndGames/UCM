package com.alexander.ucm;

import com.alexander.ucm.move.DragTip;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.Test;

import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DragTipTests {
	private static final double LENGTH = 2.4;
	private Vec3 hand = new Vec3(0.5, 64.7, 0.5);
	private DragTip tip = DragTip.start(hand, 90);

	private static Function<BlockPos, VoxelShape> floor(int top) {
		return pos -> pos.getY() <= top ? Shapes.block() : Shapes.empty();
	}

	private void walk(int ticks, Vec3 step, float yaw, double side, Function<BlockPos, VoxelShape> shapes) {
		for (int i = 0; i < ticks; i++) {
			hand = hand.add(step);
			tip = tip.step(hand, hand.y - 0.7, yaw, false, LENGTH, side, shapes);
			assertEquals(LENGTH, tip.at().distanceTo(hand), 1.0E-6);
		}
	}

	private double behind(float yaw) {
		return Math.toDegrees(DragTip.angle(tip.at().subtract(hand), yaw, false));
	}

	@Test
	void aStraightWalkEndsDirectlyBehind() {
		walk(60, new Vec3(0, 0, 0.2), 0, 0, floor(63));
		assertEquals(0, behind(0), 0.1);
		assertEquals(hand.x, tip.at().x, 0.01);
		assertTrue(tip.at().z < hand.z - 1);
		assertEquals(64, tip.at().y, 1.0E-6);
		assertTrue(tip.scrapes());
		// yaw 0 looks to +z, the right hand is at -x
		walk(20, new Vec3(0, 0, 0.2), 0, 0.4, floor(63));
		assertEquals(hand.x - 0.4, tip.at().x, 0.02);
	}

	@Test
	void aTurnSwingsOverInSeveralTicks() {
		for (float yaw : new float[]{90, -90}) {
			walk(60, new Vec3(0, 0, 0.2), 0, 0, floor(63));
			Vec3 step = new Vec3(yaw > 0 ? -0.2 : 0.2, 0, 0);
			walk(1, step, yaw, 0, floor(63));
			assertTrue(Math.abs(behind(yaw)) > 55, behind(yaw) + " after one tick");
			walk(4, step, yaw, 0, floor(63));
			assertTrue(Math.abs(behind(yaw)) > 10, behind(yaw) + " after five");
			walk(60, step, yaw, 0, floor(63));
			assertEquals(0, behind(yaw), 1);
		}
	}

	@Test
	void aTurnOnTheSpotEndsBehindToo() {
		walk(60, new Vec3(0, 0, 0.2), 0, 0, floor(63));
		walk(30, Vec3.ZERO, 170, 0, floor(63));
		assertTrue(Math.abs(behind(170)) <= 52, behind(170) + "");
		Vec3 rests = tip.at();
		walk(10, Vec3.ZERO, 170, 0, floor(63));
		assertEquals(0, rests.distanceTo(tip.at()), 1.0E-6);
	}

	@Test
	void theTipFollowsTheGroundUpAndDown() {
		walk(60, new Vec3(0, 0, 0.2), 0, 0, floor(64));
		assertEquals(65, tip.at().y, 1.0E-6);
		walk(1, Vec3.ZERO, 0, 0, floor(62));
		assertEquals(63, tip.at().y, 1.0E-6);
		// over a drop it stays level with the feet and touches nothing
		walk(1, Vec3.ZERO, 0, 0, floor(60));
		assertEquals(64, tip.at().y, 1.0E-6);
		assertFalse(tip.scrapes());
	}

	@Test
	void aShortBladeScrapesOnlyWhenItGetsThere() {
		assertTrue(tip.step(hand, 64, 0, false, 0.68, 0.4, floor(63)).scrapes());
		assertFalse(tip.step(hand, 64, 0, false, 0.5, 0.4, floor(63)).scrapes());
	}
}
