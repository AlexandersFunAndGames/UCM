package com.alexander.ucm.editor.anim;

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
		return now == picked ? values()[picked.ordinal() + 1] : picked;
	}
}
