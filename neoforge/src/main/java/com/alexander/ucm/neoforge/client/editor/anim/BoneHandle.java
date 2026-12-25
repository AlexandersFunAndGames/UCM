package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.editor.anim.Euler;
import com.lowdragmc.lowdraglib2.math.ITransform;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import javax.annotation.Nullable;

final class BoneHandle implements ITransform {
	private final AnimationScreen screen;
	// the first key can change the rest pose mid drag
	@Nullable
	private Preview.Posed held;
	private final Vector3f turned = new Vector3f();

	BoneHandle(AnimationScreen screen) {
		this.screen = screen;
	}

	private Preview.Posed bone() {
		return screen.preview().posed(screen.bone());
	}

	private Preview.Posed rest() {
		if (!screen.press.isDown()) return bone();
		if (held == null) {
			held = bone();
			turned.set(held.rotation());
		}
		return held;
	}

	void release() {
		held = null;
	}

	@Override
	public Vector3f localPosition() {
		return new Vector3f(bone().position()).div(16);
	}

	@Override
	public Quaternionf localRotation() {
		Vector3f angles = bone().rotation();
		return new Quaternionf().rotationZYX(angles.z, angles.y, angles.x);
	}

	@Override
	public Vector3f localScale() {
		return bone().scale();
	}

	@Override
	public void localPosition(Vector3f position) {
		write(Kind.POSITION, new Vector3f(position).mul(16).sub(rest().restPosition()));
	}

	@Override
	public void localRotation(Quaternionf rotation) {
		Preview.Posed rest = rest();
		turned.set(Euler.near(rotation, screen.press.isDown() ? turned : rest.rotation(), new Vector3f()));
		write(Kind.ROTATION, new Vector3f(turned).sub(rest.restRotation()));
	}

	@Override
	public void localScale(Vector3f scale) {
		write(Kind.SCALE, new Vector3f(scale).sub(rest().restScale()));
	}

	@Override
	public Vector3f position() {
		return bone().parent().transformPosition(localPosition()).add(screen.hinges.offset());
	}

	@Override
	public Quaternionf rotation() {
		return parentRotation().mul(localRotation());
	}

	@Override
	public void position(Vector3f position) {
		localPosition(new Matrix4f(bone().parent()).invert().transformPosition(new Vector3f(position).sub(screen.hinges.offset())));
	}

	@Override
	public void rotation(Quaternionf rotation) {
		localRotation(parentRotation().conjugate().mul(rotation));
	}

	// unnormalized because many mob renderers scale the model
	private Quaternionf parentRotation() {
		Quaternionf rotation = bone().parent().getUnnormalizedRotation(new Quaternionf());
		// a parent scaled to 0 gives NaN
		return rotation.isFinite() ? rotation : rotation.identity();
	}

	private void write(Kind kind, Vector3f value) {
		int digits = kind == Kind.SCALE ? 100 : 10;
		for (int i = 0; i < 3; i++) value.setComponent(i, (float) Mth.floor(value.get(i) / kind.factor(i) * digits + 0.5F) / digits);
		screen.setValue(kind, value.x, value.y, value.z);
	}
}
