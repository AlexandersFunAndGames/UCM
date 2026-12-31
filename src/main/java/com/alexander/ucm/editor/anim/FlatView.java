package com.alexander.ucm.editor.anim;

import org.joml.Vector3f;

import javax.annotation.Nullable;

// each pickable view sits right before its opposite
public enum FlatView {
	FRONT(90, 0), BACK(270, 0), SIDE(180, 0), OTHER_SIDE(0, 0), TOP(270, 89.9F), BOTTOM(270, -89.9F);

	public final float yaw, pitch;

	FlatView(float yaw, float pitch) {
		this.yaw = yaw;
		this.pitch = pitch;
	}

	public static FlatView next(@Nullable FlatView now, FlatView picked) {
		return now == picked ? values()[picked.ordinal() ^ 1] : picked;
	}

	// from the middle of the scene to a camera turned this way
	public static Vector3f facing(float yaw, float pitch) {
		double turn = Math.toRadians(yaw), tilt = Math.toRadians(pitch);
		return new Vector3f((float) (Math.cos(tilt) * Math.cos(turn)), (float) Math.sin(tilt), (float) (Math.cos(tilt) * Math.sin(turn)));
	}

	// the axis this view looks down
	public Vector3f axis() {
		return facing(yaw, pitch).round();
	}
}
