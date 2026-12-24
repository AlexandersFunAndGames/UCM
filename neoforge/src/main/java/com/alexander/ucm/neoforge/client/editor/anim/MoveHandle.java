package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.move.MoveParser;
import com.lowdragmc.lowdraglib2.math.ITransform;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

abstract class MoveHandle implements ITransform {
	static Vec3 way(Vector3f to) {
		return new Vec3(to.z, to.y, -to.x);
	}

	static Vec3 rounded(Vec3 way) {
		return new Vec3(rounded(way.x), rounded(way.y), rounded(way.z));
	}

	private static double rounded(double number) {
		return Mth.clamp(Math.round(number * 100) / 100.0, -MoveParser.MAX_RANGE, MoveParser.MAX_RANGE);
	}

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
