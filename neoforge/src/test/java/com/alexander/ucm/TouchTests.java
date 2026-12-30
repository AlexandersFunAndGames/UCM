package com.alexander.ucm;

import com.alexander.ucm.move.Blade;
import com.alexander.ucm.move.Touch;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.Test;

import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TouchTests {
	private static final Function<BlockPos, VoxelShape> FLOOR = pos -> pos.getY() < 64 ? Shapes.block() : Shapes.empty();

	@Test
	void swingIntoTheFloor() {
		Blade before = blade(0, 65.5, 65.2), now = blade(0, 65, 63.5);
		Touch touch = Touch.of(before, now, 0.05, false, FLOOR);
		assertEquals(64, touch.at().y, 0.01);
		assertEquals(new Vec3(0, 1, 0), touch.normal());
		assertTrue(touch.dir().y < 0, "moved " + touch.dir());
		double along = touch.at().z / 1.5;
		double moved = now.hand().lerp(now.tip(), along).distanceTo(before.hand().lerp(before.tip(), along));
		assertEquals(moved / 0.05, touch.speed(), moved / 0.05 * 0.1);
	}

	@Test
	void swingThroughAThinWall() {
		Function<BlockPos, VoxelShape> wall = pos -> pos.getX() == 0 ? Shapes.block() : Shapes.empty();
		Touch touch = Touch.of(blade(-1.6, 1.5, 1.5), blade(2.5, 1.5, 1.5), 0.05, false, wall);
		assertNotNull(touch);
		assertEquals(0, touch.at().x, 0.01);
		assertEquals(new Vec3(-1, 0, 0), touch.normal());
	}

	@Test
	void sidewaysIntoAPillar() {
		Function<BlockPos, VoxelShape> pillar = pos -> pos.getX() == 0 && pos.getY() == 1 && pos.getZ() == 1 ? Shapes.block() : Shapes.empty();
		Touch touch = Touch.of(blade(-1.6, 1.5, 1.5), blade(2.5, 1.5, 1.5), 0.05, false, pillar);
		assertEquals(0, touch.at().x, 0.01);
		assertEquals(new Vec3(-1, 0, 0), touch.normal());
	}

	@Test
	void onlyBlocksItReaches() {
		assertNull(Touch.of(blade(0, 66, 66), blade(1, 66, 65), 0.05, false, FLOOR));
		Blade sunk = blade(0, 63.5, 63.2);
		Touch touch = Touch.of(sunk, sunk, 0, false, FLOOR);
		assertEquals(0, touch.speed());
		assertEquals(0, touch.at().x, 0.01);
		assertEquals(63.5 - touch.at().z / 5, touch.at().y, 0.01);
	}

	// points along +z
	private static Blade blade(double x, double base, double tip) {
		return new Blade(new Vec3(x, base, 0), new Vec3(x, tip, 1.5));
	}
}
