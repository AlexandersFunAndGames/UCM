package com.alexander.ucm.neoforge.client.editor.anim;

import com.lowdragmc.lowdraglib2.math.ITransform;
import org.joml.Quaternionf;
import org.joml.Vector3f;

abstract class MoveHandle implements ITransform {
	@Override
	public Quaternionf rotation() {
		return new Quaternionf();
	}

	@Override
	public void rotation(Quaternionf rotation) {
	}

	@Override
	public Vector3f localPosition() {
		return position();
	}

	@Override
	public void localPosition(Vector3f to) {
		position(to);
	}

	@Override
	public Quaternionf localRotation() {
		return rotation();
	}

	@Override
	public void localRotation(Quaternionf rotation) {
	}

	@Override
	public Vector3f localScale() {
		return new Vector3f(1);
	}

	@Override
	public void localScale(Vector3f scale) {
	}
}
