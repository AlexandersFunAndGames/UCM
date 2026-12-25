package com.alexander.ucm.editor.anim;

import com.alexander.ucm.move.Move;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

// the area Hits checks, attacker at 0 0 0 looking +z
public final class HitOutline {
	public static List<List<Vec3>> loops(Move.Area area, double eye, double height) {
		List<List<Vec3>> loops = switch (area.shape()) {
			case ARC -> List.of(arc(area, 0), arc(area, area.tall(height)));
			case BOX -> List.of(box(area, eye - area.size().y / 2), box(area, eye + area.size().y / 2));
			case SPHERE, BLADE, THROWN -> sphere(area.range(), eye);
		};
		Vec3 middle = middle(area);
		return loops.stream().map(loop -> loop.stream().map(point -> point.yRot(-area.yaw() * Mth.DEG_TO_RAD).add(middle)).toList()).toList();
	}

	public static List<List<Vec3>> flight(Vec3 from, Vec3 to, double width) {
		Vec3 along = to.subtract(from).normalize().scale(width / 2);
		Vec3 side = along.cross(new Vec3(0, 1, 0)).normalize().scale(width / 2);
		Vec3 up = side.cross(along).normalize().scale(width / 2);
		Vec3 near = from.subtract(along), far = to.add(along);
		List<Vec3> low = Stream.of(near.add(side), far.add(side), far.subtract(side), near.subtract(side)).map(corner -> corner.subtract(up)).toList();
		return List.of(low, low.stream().map(corner -> corner.add(up.scale(2))).toList());
	}

	// here forward is +z and right is -x
	public static Vec3 middle(Move.Area area) {
		return new Vec3(-area.offset().z, area.offset().y, area.offset().x);
	}

	private static List<Vec3> arc(Move.Area area, double y) {
		List<Vec3> points = new ArrayList<>();
		if (area.angle() < 360) points.add(new Vec3(0, y, 0));
		int steps = Math.max(1, Mth.ceil(area.angle() / 8));
		for (int i = 0; i <= steps; i++) {
			double angle = (area.angle() * i / steps - area.angle() / 2) * Mth.DEG_TO_RAD;
			points.add(new Vec3(-Math.sin(angle) * area.range(), y, Math.cos(angle) * area.range()));
		}
		return points;
	}

	private static List<Vec3> box(Move.Area area, double y) {
		double side = area.size().x / 2, depth = area.size().z;
		return List.of(new Vec3(-side, y, 0), new Vec3(-side, y, depth), new Vec3(side, y, depth), new Vec3(side, y, 0));
	}

	private static List<List<Vec3>> sphere(double range, double eye) {
		List<List<Vec3>> rings = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
		for (int i = 0; i < 48; i++) {
			double a = Math.cos(i * Math.PI / 24) * range, b = Math.sin(i * Math.PI / 24) * range;
			rings.get(0).add(new Vec3(a, eye, b));
			rings.get(1).add(new Vec3(a, eye + b, 0));
			rings.get(2).add(new Vec3(0, eye + a, b));
		}
		return rings;
	}

	private HitOutline() {
	}
}
