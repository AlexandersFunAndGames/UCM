package com.alexander.ucm.effect;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

// the math behind world layers
public final class WorldShapes {
	public static final int MAX_CRACKS = 128, MAX_HOPS = 96;
	// seconds one block takes up and down
	public static final float HOP = 0.4F;
	private static final int DEEPEST = 8;
	private static final float LIFT = 0.01F;
	private static final Vec3 UP = new Vec3(0, 1, 0);

	public record Surface(Vec3 point, Vec3 normal) {
	}

	public record Corner(Vec3 pos, float u, float v) {
	}

	// a quad, counterclockwise seen from the front
	public record Piece(Corner a, Corner b, Corner c, Corner d) {
	}

	// distance is from the middle to the middle of the block's face
	public record Picked(BlockPos pos, double distance) {
	}

	private WorldShapes() {
	}

	// shapes gives a block's collision shape
	@Nullable
	public static Surface surface(Vec3 point, @Nullable Vec3 normal, Function<BlockPos, VoxelShape> shapes) {
		if (normal != null && normal.lengthSqr() > 0) return new Surface(point, normal);
		for (BlockPos pos = BlockPos.containing(point); pos.getY() >= point.y - DEEPEST - 1; pos = pos.below()) {
			// only as high as the block is right under the point, z goes first
			double height = shapes.apply(pos).max(Direction.Axis.Y, point.z - pos.getZ(), point.x - pos.getX());
			if (height <= 0) continue;
			double y = pos.getY() + height;
			return point.y - y <= DEEPEST ? new Surface(new Vec3(point.x, y, point.z), UP) : null;
		}
		return null;
	}

	// total is fade_in, length and fade_out together
	public static float ringRadius(float from, float to, float age, float total) {
		return age < total ? Mth.lerp(age / total, from, to) : to;
	}

	public static float ringBand(float width, float radius) {
		return Math.min(width, radius);
	}

	// both ends are in it
	public static Vec3[] jaggedPath(Vec3 from, Vec3 to, float jagged, long seed) {
		Vec3 line = to.subtract(from), way = line.normalize();
		Vec3 side = way.cross(Math.abs(way.y) > 0.99 ? new Vec3(1, 0, 0) : UP).normalize(), other = way.cross(side);
		Vec3[] path = new Vec3[jagged == 0 ? 2 : Mth.clamp((int) Math.round(line.length() * 2), 4, 64)];
		// neighboring seeds start out alike without the mixing
		RandomSource random = RandomSource.create(RandomSupport.mixStafford13(seed));
		path[0] = from;
		path[path.length - 1] = to;
		for (int i = 1; i < path.length - 1; i++) {
			float angle = random.nextFloat() * Mth.TWO_PI, far = random.nextFloat() * jagged;
			path[i] = from.add(line.scale((double) i / (path.length - 1))).add(side.scale(Mth.cos(angle) * far)).add(other.scale(Mth.sin(angle) * far));
		}
		return path;
	}

	// the wave runs from the middle to the rim over length, blocks near the rim hop a third as high
	public static float hop(float age, double distance, float radius, float length, float height) {
		float out = (float) Math.min(distance / radius, 1), t = (age - length * out) / HOP;
		if (t <= 0 || t >= 1) return 0;
		return height * (1 - out * 2 / 3) * 4 * t * (1 - t);
	}

	public static int crackStage(double distance, float radius, float strength) {
		return Mth.clamp((int) Math.round(9 * strength * (1 - distance / radius)), 0, 9);
	}

	// degrees that point the top of a decal along the direction
	public static float swingTurn(Direction face, Vec3 direction) {
		Vec3 right = right(face), down = right.cross(normal(face));
		return (float) (Math.atan2(direction.dot(right), -direction.dot(down)) * Mth.RAD_TO_DEG);
	}

	// degrees turn it clockwise, shows is asked about the block behind: a full face there and nothing covering it
	public static List<Piece> decal(Vec3 center, Direction face, float size, float degrees, Predicate<BlockPos> shows) {
		Vec3 normal = normal(face), right = right(face), down = right.cross(normal);
		// x runs right and y down along the face
		Vec3 middle = new Vec3(center.dot(right), center.dot(down), 0);
		double plane = center.dot(normal);
		float cos = Mth.cos(degrees * Mth.DEG_TO_RAD), sin = Mth.sin(degrees * Mth.DEG_TO_RAD);
		Vec3 across = new Vec3(cos, sin, 0).scale(size / 2), along = new Vec3(-sin, cos, 0).scale(size / 2);
		List<Vec3> square = List.of(middle.subtract(across).subtract(along), middle.subtract(across).add(along), middle.add(across).add(along),
			middle.add(across).subtract(along));
		double reach = size / 2 * (Math.abs(cos) + Math.abs(sin));
		List<Piece> pieces = new ArrayList<>();
		for (int x = Mth.floor(middle.x - reach); x < middle.x + reach; x++) {
			for (int y = Mth.floor(middle.y - reach); y < middle.y + reach; y++) {
				Vec3 behind = right.scale(x + 0.5).add(down.scale(y + 0.5)).add(normal.scale(plane - 0.5));
				if (!shows.test(BlockPos.containing(behind))) continue;
				List<Vec3> kept = clip(clip(square, new Vec3(1, 0, 0), x), new Vec3(-1, 0, 0), -x - 1);
				kept = clip(clip(kept, new Vec3(0, 1, 0), y), new Vec3(0, -1, 0), -y - 1);
				if (area(kept) < 1.0E-6) continue;
				List<Corner> corners = new ArrayList<>(kept.size());
				for (Vec3 point : kept) {
					Vec3 from = point.subtract(middle);
					Vec3 pos = right.scale(point.x).add(down.scale(point.y)).add(normal.scale(plane + LIFT));
					corners.add(new Corner(pos, (float) ((from.x * cos + from.y * sin) / size + 0.5), (float) ((from.y * cos - from.x * sin) / size + 0.5)));
				}
				for (int i = 1; i < corners.size() - 1; i += 2) {
					pieces.add(new Piece(corners.get(0), corners.get(i), corners.get(i + 1), corners.get(Math.min(i + 2, corners.size() - 1))));
				}
			}
		}
		return pieces;
	}

	// the blocks behind the face within radius, nearest first
	public static List<Picked> blocks(Vec3 center, Direction face, float radius, int cap, Predicate<BlockPos> takes) {
		Vec3 normal = normal(face), right = right(face), down = right.cross(normal);
		double middleX = center.dot(right), middleY = center.dot(down), plane = center.dot(normal);
		List<Picked> picked = new ArrayList<>();
		for (int x = Mth.floor(middleX - radius); x < middleX + radius; x++) {
			for (int y = Mth.floor(middleY - radius); y < middleY + radius; y++) {
				double distance = Math.hypot(x + 0.5 - middleX, y + 0.5 - middleY);
				if (distance > radius) continue;
				BlockPos pos = BlockPos.containing(right.scale(x + 0.5).add(down.scale(y + 0.5)).add(normal.scale(plane - 0.5)));
				if (takes.test(pos)) picked.add(new Picked(pos, distance));
			}
		}
		picked.sort(Comparator.comparingDouble(Picked::distance));
		return picked.size() > cap ? picked.subList(0, cap) : picked;
	}

	private static Vec3 normal(Direction face) {
		return Vec3.atLowerCornerOf(face.getNormal());
	}

	private static Vec3 right(Direction face) {
		return face.getAxis().isVertical() ? new Vec3(1, 0, 0) : UP.cross(normal(face));
	}

	// the part of the polygon where point dot in is at least min
	private static List<Vec3> clip(List<Vec3> polygon, Vec3 in, double min) {
		List<Vec3> kept = new ArrayList<>();
		for (int i = 0; i < polygon.size(); i++) {
			Vec3 a = polygon.get(i), b = polygon.get((i + 1) % polygon.size());
			double first = a.dot(in) - min, second = b.dot(in) - min;
			if (first >= 0) kept.add(a);
			if (first * second < 0) kept.add(a.lerp(b, first / (first - second)));
		}
		return kept;
	}

	private static double area(List<Vec3> polygon) {
		double twice = 0;
		for (int i = 0; i < polygon.size(); i++) {
			Vec3 a = polygon.get(i), b = polygon.get((i + 1) % polygon.size());
			twice += a.x * b.y - b.x * a.y;
		}
		return Math.abs(twice) / 2;
	}
}
