package com.alexander.ucm.move;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.function.Function;

// where a blade met a block, dir and speed are how that point of the blade moved
public record Touch(Vec3 at, Vec3 normal, Vec3 dir, float speed, BlockPos pos) {
	private static final double GAP = 0.25, MAX_SPEED = 200;

	// both blades in world space, seconds apart. clear when before was already tested and touched nothing
	@Nullable
	public static Touch of(Blade before, Blade now, double seconds, boolean clear, Function<BlockPos, VoxelShape> shapes) {
		double far = Math.max(before.tip().distanceTo(now.tip()), before.hand().distanceTo(now.hand()));
		int steps = Math.max(1, Mth.ceil(far / GAP));
		for (int i = clear ? 1 : 0; i <= steps; i++) {
			Blade line = before.toward(now, (double) i / steps);
			BlockHitResult hit = first(line.hand(), line.tip(), shapes);
			if (hit == null) continue;
			// the hilt is already in there, so see which face the blade came through
			if (hit.isInside()) {
				Blade earlier = before.toward(now, (i - 1.0) / steps);
				BlockHitResult crossed = first(earlier.tip(), line.tip(), shapes);
				if (crossed == null || crossed.isInside()) crossed = first(earlier.hand(), line.hand(), shapes);
				if (crossed != null && !crossed.isInside()) hit = crossed;
			} else if (i > 0) {
				// a sideways hit goes in through the side it moved into, not the one facing the hilt
				Vec3 in = hit.getLocation().add(line.tip().subtract(line.hand()).normalize().scale(0.001));
				Blade earlier = before.toward(now, (i - 1.0) / steps);
				BlockHitResult crossed = first(earlier.hand().lerp(earlier.tip(), along(line, in)), in, shapes);
				if (crossed != null && !crossed.isInside()) hit = crossed;
			}
			double along = along(line, hit.getLocation());
			Vec3 moved = now.hand().lerp(now.tip(), along).subtract(before.hand().lerp(before.tip(), along));
			float speed = seconds > 0 ? (float) Math.min(moved.length() / seconds, MAX_SPEED) : 0;
			return new Touch(hit.getLocation(), Vec3.atLowerCornerOf(hit.getDirection().getNormal()), moved.normalize(), speed, hit.getBlockPos());
		}
		return null;
	}

	// how far up the line a point is, 0 at the hand
	private static double along(Blade line, Vec3 point) {
		Vec3 axis = line.tip().subtract(line.hand());
		return Mth.clamp(point.subtract(line.hand()).dot(axis) / axis.lengthSqr(), 0, 1);
	}

	// the one closest to from
	@Nullable
	private static BlockHitResult first(Vec3 from, Vec3 to, Function<BlockPos, VoxelShape> shapes) {
		return BlockGetter.traverseBlocks(from, to, shapes, (s, pos) -> {
			BlockHitResult hit = s.apply(pos).clip(from, to, pos);
			// fences and walls stick up out of their block
			BlockPos under = pos.below();
			BlockHitResult low = s.apply(under).clip(from, to, under);
			if (low != null && (hit == null || low.getLocation().distanceToSqr(from) < hit.getLocation().distanceToSqr(from)))
				return low;
			return hit == null ? null : hit.withPosition(pos.immutable());
		}, s -> null);
	}
}
