package com.alexander.ucm.neoforge.client.anim;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class HeldItem {
	final Matrix4f body = new Matrix4f();
	final Quaternionf lastTurn = new Quaternionf();
	boolean reached, taken;

	public Matrix4f between(Matrix4f hand, Matrix4f held, float weight) {
		Vector3f position = hand.getTranslation(new Vector3f()).lerp(held.getTranslation(new Vector3f()), weight);
		Quaternionf from = rotation(hand), to = rotation(held);
		Matrix4f scale = unturned(hand, from).lerp(unturned(held, to), weight);
		Quaternionf delta = from.conjugate(new Quaternionf()).mul(to);
		// keep last frame's quaternion sign, or the blend flips past 180 degrees
		if (delta.dot(lastTurn) < 0) delta.mul(-1);
		lastTurn.set(delta);
		float sin = Vector3f.length(delta.x, delta.y, delta.z);
		// equal turns have no axis, joml makes that NaN
		if (sin > 0) from.rotateAxis(2 * (float) Math.atan2(sin, delta.w) * weight, delta.x, delta.y, delta.z);
		return new Matrix4f().translation(position).rotate(from).mul(scale);
	}

	private static Quaternionf rotation(Matrix4f matrix) {
		// a mirrored matrix has no pure rotation, the flip stays in the scale
		Matrix4f turned = matrix.determinant3x3() < 0 ? matrix.scale(-1, 1, 1, new Matrix4f()) : matrix;
		// uneven scales on turned bones leave it a bit off unit length
		return turned.getUnnormalizedRotation(new Quaternionf()).normalize();
	}

	private static Matrix4f unturned(Matrix4f matrix, Quaternionf turn) {
		return new Matrix4f().rotation(turn.conjugate(new Quaternionf())).mul(new Matrix4f(matrix).setTranslation(0, 0, 0));
	}
}
