package com.alexander.ucm.editor.anim;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

public final class BladeAim {
	private static final float MAX_BEND = (float) Math.toRadians(100);

	public record Turn(Quaternionf arm, Quaternionf item) {
	}

	// parent, shoulder, arm, grip, item, tip. blocks, tip has item scale
	public static Turn solve(Matrix4fc parent, Vector3fc shoulder, Matrix4fc grip, Vector3fc tip, Turn now, Vector3fc target) {
		Vector3f goal = parent.invert(new Matrix4f()).transformPosition(target, new Vector3f()).sub(shoulder);
		Matrix4f toGrip = grip.invert(new Matrix4f());
		Vector3f forearm = toGrip.transformPosition(new Vector3f()).negate();
		Vector3f blade = now.item.transform(tip, new Vector3f());
		Vector3f axis = forearm.cross(blade, new Vector3f());
		if (parallel(axis, forearm, blade)) {
			Vector3f toward = toGrip.transformPosition(now.arm.transformInverse(goal, new Vector3f()));
			forearm.cross(toward, axis);
			if (parallel(axis, forearm, toward)) forearm.cross(0, 0, -1, axis);
		}
		axis.normalize();

		float bend = forearm.angle(blade), wanted = goal.length();
		// don't snap a pose that's already past the limit
		float open = 0, closed = Math.max(MAX_BEND, bend);
		Quaternionf wrist = new Quaternionf();
		Vector3f reached = new Vector3f();
		// bisection still works on a straight arm, the law of cosines doesn't
		for (int i = 0; i < 24; i++) {
			float middle = (open + closed) / 2;
			grip.transformPosition(wrist.rotationAxis(middle - bend, axis).transform(blade, reached));
			if (reached.length() > wanted) open = middle;
			else closed = middle;
		}
		Quaternionf arm = new Quaternionf().rotationTo(now.arm.transform(reached), goal).mul(now.arm);
		// not finite when something is scaled to 0
		return arm.isFinite() ? new Turn(arm, wrist.mul(now.item)) : now;
	}

	private static boolean parallel(Vector3f cross, Vector3f a, Vector3f b) {
		return cross.lengthSquared() < 1e-4F * a.lengthSquared() * b.lengthSquared();
	}

	// NaN while the tip is still
	public static float roll(Quaternionfc item, Vector3fc tip, Vector3fc edge, Vector3fc travel) {
		Vector3f axis = tip.normalize(new Vector3f());
		Vector3f way = item.transformInverse(travel, new Vector3f());
		way.fma(-way.dot(axis), axis);
		if (way.lengthSquared() < 1e-8F) return Float.NaN;
		float roll = edge.angleSigned(way, axis);
		return roll - Math.round(roll / Math.PI) * (float) Math.PI;
	}

	@Nullable
	public static List<Vector3f> arc(Vector3f from, Vector3f to, int keys) {
		Quaternionf start = quaternion(from), end = quaternion(to);
		float angle = 2 * (float) Math.acos(Math.min(1, Math.abs(start.dot(end))));
		float[] ways = angle < 0.02F ? new float[] {1} : new float[] {1, 1 - (float) (2 * Math.PI) / angle};
		for (float way : ways) {
			List<Vector3f> between = new ArrayList<>();
			Vector3f last = from;
			for (int i = 1; i <= keys; i++) {
				// slerp extrapolates past 1
				last = Euler.near(start.slerp(end, way * i / (keys + 1), new Quaternionf()), last, new Vector3f());
				between.add(last);
			}
			if (Euler.near(end, last, new Vector3f()).distance(to) < 0.01F) return between;
		}
		return null;
	}

	static Quaternionf quaternion(Vector3f angles) {
		return new Quaternionf().rotationZYX(angles.z, angles.y, angles.x);
	}

	private BladeAim() {
	}
}
