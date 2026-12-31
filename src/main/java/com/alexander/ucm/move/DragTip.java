package com.alexander.ucm.move;

import com.alexander.ucm.effect.WorldShapes;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.function.Function;

// the tip of a weapon pulled along by the hand. scrapes is false while it hangs in the air
public record DragTip(Vec3 at, boolean scrapes) {
	// how far the ground can be above or below the feet
	private static final double CLIMB = 1.5;
	// a normal sword only just gets there
	private static final double NEARLY = 0.1;
	// radians, a tip further in front of the body than this goes around the outside
	private static final double AROUND = -1.8;
	// further out the grip ends up in the holder's belly
	private static final double WIDEST = 0.9;

	public static DragTip start(Vec3 hand, float bodyYaw) {
		return new DragTip(hand.add(direction(0, bodyYaw, false)), false);
	}

	// one tick, side is how far the tip rests outside the hand
	public DragTip step(Vec3 hand, double feet, float bodyYaw, boolean left, double length, double side, Function<BlockPos, VoxelShape> shapes) {
		double flat = flat(hand.y - feet, length);
		double angle = pushed(angle(at.subtract(hand), bodyYaw, left), Math.asin(Math.min(side / flat, 0.3)));
		Vec3 way = direction(angle, bodyYaw, left), over = hand.add(way.scale(flat));
		WorldShapes.Surface under = WorldShapes.surface(new Vec3(over.x, feet + CLIMB, over.z), null, shapes);
		boolean found = under != null && Math.abs(under.point().y - feet) <= CLIMB;
		double drop = hand.y - (found ? under.point().y : feet);
		flat = flat(drop, length);
		double down = down(drop, length);
		return new DragTip(hand.add(way.x * flat, -down, way.z * flat), found && drop - down < NEARLY);
	}

	// radians, 0 is straight behind the body and positive away from it on the side of the hand
	public static double angle(Vec3 from, float bodyYaw, boolean left) {
		return Math.atan2(from.dot(direction(Math.PI / 2, bodyYaw, left)), from.dot(direction(0, bodyYaw, left)));
	}

	private static Vec3 direction(double angle, float bodyYaw, boolean left) {
		double turn = bodyYaw * Mth.DEG_TO_RAD + (left ? angle : -angle);
		return new Vec3(Math.sin(turn), 0, -Math.cos(turn));
	}

	// a weapon too short for the ground keeps pointing a bit backwards
	public static double down(double drop, double length) {
		return Mth.clamp(drop, -length * 0.95, length * 0.95);
	}

	public static double flat(double drop, double length) {
		double down = down(drop, length);
		return Math.sqrt(length * length - down * down);
	}

	private static double pushed(double angle, double rest) {
		if (angle < AROUND) angle += 2 * Math.PI;
		double gap = Mth.clamp(angle, rest, WIDEST) - angle;
		return angle + Math.copySign(Math.min(Math.abs(gap), 0.07 + 0.15 * Math.abs(gap)), gap);
	}
}
