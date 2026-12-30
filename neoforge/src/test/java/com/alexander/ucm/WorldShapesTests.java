package com.alexander.ucm;

import com.alexander.ucm.effect.WorldShapes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldShapesTests {
	private static final Vec3 UP = new Vec3(0, 1, 0), START = new Vec3(0, 64, 0), END = new Vec3(10, 64, 0);

	@Test
	void theSurfaceIsTheGroundBelowOrTheTouchedFace() {
		Vec3 over = new Vec3(0.5, 67, 0.5);
		assertEquals(new WorldShapes.Surface(new Vec3(0.5, 64, 0.5), UP), WorldShapes.surface(over, null, floor(63)));
		assertEquals(new WorldShapes.Surface(new Vec3(0.5, 64, 0.5), UP), WorldShapes.surface(over, Vec3.ZERO, floor(63)));
		assertNull(WorldShapes.surface(over, null, floor(57)));
		Vec3 east = new Vec3(1, 0, 0);
		assertEquals(new WorldShapes.Surface(over, east), WorldShapes.surface(over, east, pos -> Shapes.empty()));
		// standing on the low half of a stair
		VoxelShape stair = Shapes.or(Shapes.box(0, 0, 0, 1, 0.5, 1), Shapes.box(0.5, 0.5, 0, 1, 1, 1));
		Vec3 low = new Vec3(0.25, 63.5, 0.5);
		assertEquals(new WorldShapes.Surface(low, UP), WorldShapes.surface(low, null, pos -> pos.getY() == 63 ? stair : Shapes.empty()));
	}

	@Test
	void theRingGrowsAndItsBandFitsInIt() {
		assertEquals(3, WorldShapes.ringRadius(1, 5, 1, 2), 0.001);
		assertEquals(5, WorldShapes.ringRadius(1, 5, 3, 2), 0.001);
		assertEquals(0.3F, WorldShapes.ringBand(0.5F, 0.3F));
	}

	@Test
	void aJaggedPathKeepsItsEndsAndStaysNearTheLine() {
		Vec3[] path = WorldShapes.jaggedPath(START, END, 0.4F, 1);
		assertEquals(20, path.length, 1);
		assertEquals(START, path[0]);
		assertEquals(END, path[path.length - 1]);
		for (Vec3 joint : path) assertTrue(Math.hypot(joint.y - 64, joint.z) <= 0.4001, "it strayed to " + joint);
		assertArrayEquals(path, WorldShapes.jaggedPath(START, END, 0.4F, 1));
		assertTrue(!Arrays.equals(path, WorldShapes.jaggedPath(START, END, 0.4F, 2)));
		for (Vec3 joint : WorldShapes.jaggedPath(START, END, 0, 1)) assertEquals(0, Math.hypot(joint.y - 64, joint.z), 0.0001);
	}

	@Test
	void debrisHopsAsTheWaveReachesIt() {
		assertEquals(0, WorldShapes.hop(0.2F, 2, 4, 1, 0.6F));
		assertEquals(0.6F, WorldShapes.hop(0.2F, 0, 4, 1, 0.6F), 0.01);
		assertEquals(0.2F, WorldShapes.hop(1.2F, 4, 4, 1, 0.6F), 0.01);
		assertEquals(0, WorldShapes.hop(0.9F, 2, 4, 1, 0.6F), 0.001);
	}

	@Test
	void aDecalLiesOnEveryFace() {
		for (Direction face : Direction.values()) {
			Vec3 normal = Vec3.atLowerCornerOf(face.getNormal());
			double plane = START.dot(normal);
			List<WorldShapes.Piece> pieces = WorldShapes.decal(START, face, 2, 0, pos -> Vec3.atCenterOf(pos).dot(normal) < plane);
			assertEquals(4, pieces.size(), face.getName());
			double area = 0;
			for (WorldShapes.Piece piece : pieces) {
				Vec3 a = piece.a().pos(), b = piece.b().pos(), c = piece.c().pos(), d = piece.d().pos();
				area += c.subtract(a).cross(d.subtract(b)).length() / 2;
				// just off the face
				for (Vec3 corner : List.of(a, b, c, d)) assertEquals(plane + 0.025, corner.dot(normal), 0.024, face.getName());
			}
			assertEquals(4, area, 0.001, face.getName());
		}
	}

	@Test
	void aDecalIsCutToTheBlocksUnderIt() {
		assertPieces(4, pos -> pos.getY() == 63);
		assertPieces(3, pos -> pos.getY() == 63 && !pos.equals(new BlockPos(0, 63, 0)));
		// a covered block answers no just like air
		assertPieces(3, pos -> pos.getY() == 63 && !pos.equals(new BlockPos(-1, 63, -1)));
		assertEquals(90, WorldShapes.swingTurn(Direction.UP, new Vec3(1, -1, 0)), 0.001);
	}

	@Test
	void blocksAreTakenNearestFirst() {
		List<WorldShapes.Picked> picked = WorldShapes.blocks(new Vec3(0.5, 64, 0.5), Direction.UP, 2, 5, pos -> pos.getY() == 63);
		assertEquals(5, picked.size());
		assertEquals(new BlockPos(0, 63, 0), picked.getFirst().pos());
		assertEquals(1, picked.getLast().distance(), 0.001);
		assertEquals(9, WorldShapes.crackStage(0, 2, 1));
		assertEquals(0, WorldShapes.crackStage(2, 2, 1));
	}

	private static Function<BlockPos, VoxelShape> floor(int y) {
		return pos -> pos.getY() == y ? Shapes.block() : Shapes.empty();
	}

	private static void assertPieces(int count, Predicate<BlockPos> shows) {
		List<WorldShapes.Piece> pieces = WorldShapes.decal(START, Direction.UP, 2, 0, shows);
		assertEquals(count, pieces.size());
		double area = 0;
		for (WorldShapes.Piece piece : pieces) {
			Vec3 a = piece.a().pos(), b = piece.b().pos(), c = piece.c().pos(), d = piece.d().pos();
			area += c.subtract(a).cross(d.subtract(b)).length() / 2;
		}
		assertEquals(count, area, 0.001);
	}
}
