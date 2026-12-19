package com.alexander.ucm.editor.anim;

import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

public final class Euler {
	// closest to current, so dragging never flips an axis
	public static Vector3f near(Quaternionfc rotation, Vector3f current, Vector3f out) {
		Matrix3f m = new Matrix3f().set(rotation);
		float sinY = Mth.clamp(-m.m02, -1, 1);
		if (Math.abs(sinY) > 0.999999F) {
			// gimbal lock, keep x
			float z = sinY > 0 ? current.x - (float) Math.atan2(m.m10, m.m11) : (float) Math.atan2(-m.m10, m.m11) - current.x;
			return out.set(current.x, wrap((float) Math.asin(sinY), current.y), wrap(z, current.z));
		}
		float x = (float) Math.atan2(m.m12, m.m22);
		float y = (float) Math.atan2(-m.m02, Math.sqrt(m.m12 * m.m12 + m.m22 * m.m22));
		float z = (float) Math.atan2(m.m01, m.m00);
		Vector3f other = wrap(new Vector3f(x + Mth.PI, Mth.PI - y, z + Mth.PI), current);
		wrap(out.set(x, y, z), current);
		return other.distanceSquared(current) < out.distanceSquared(current) ? out.set(other) : out;
	}

	private static Vector3f wrap(Vector3f angles, Vector3f current) {
		return angles.set(wrap(angles.x, current.x), wrap(angles.y, current.y), wrap(angles.z, current.z));
	}

	private static float wrap(float angle, float current) {
		return angle - Math.round((angle - current) / Mth.TWO_PI) * Mth.TWO_PI;
	}

	private Euler() {
	}
}
