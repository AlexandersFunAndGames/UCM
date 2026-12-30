package com.alexander.ucm.move;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

// relative to the eyes, looking along +z with right at -x
public record Blade(Vec3 hand, Vec3 tip) {
	private static final double GAP = 0.25, THICKNESS = 0.1;

	public Blade reaching(double reach) {
		Vec3 along = tip.subtract(hand).normalize();
		double past = hand.lengthSqr() - reach * reach;
		if (past >= 0) return new Blade(hand, hand);
		double b = hand.dot(along);
		return new Blade(hand, hand.add(along.scale(Math.sqrt(b * b - past) - b)));
	}

	Blade toward(Blade to, double t) {
		return new Blade(hand.lerp(to.hand, t), tip.lerp(to.tip, t));
	}

	public Blade facing(Vec3 eye, float pitch, float yaw) {
		return new Blade(turned(hand, pitch, yaw).add(eye), turned(tip, pitch, yaw).add(eye));
	}

	private static Vec3 turned(Vec3 point, float pitch, float yaw) {
		return point.xRot(-pitch * Mth.DEG_TO_RAD).yRot(-yaw * Mth.DEG_TO_RAD);
	}

	// the arm counts too, or a stab misses a target right in front
	@Nullable
	Vec3 touch(AABB box, Vec3 eye) {
		AABB grown = box.inflate(THICKNESS);
		return grown.contains(hand) ? hand : grown.clip(hand, tip).or(() -> grown.clip(hand, eye)).orElse(null);
	}

	// an eased strike can cross half the arc in one step
	public static List<Blade> swept(List<Blade> swing, double reach) {
		List<Blade> swept = new ArrayList<>();
		Blade last = null;
		for (Blade blade : swing) {
			Blade end = blade.reaching(reach);
			int steps = last == null ? 1 : Mth.ceil(end.tip.distanceTo(last.reaching(reach).tip) / GAP);
			for (int i = 1; i < steps; i++) swept.add(last.toward(blade, (double) i / steps).reaching(reach));
			swept.add(end);
			last = blade;
		}
		return swept;
	}
}
