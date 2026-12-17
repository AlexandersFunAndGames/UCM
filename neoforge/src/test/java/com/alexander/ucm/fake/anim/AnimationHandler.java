package com.alexander.ucm.fake.anim;

import java.util.ArrayList;
import java.util.List;

public enum AnimationHandler {
	INSTANCE;

	public final List<Animation> sent = new ArrayList<>();

	public <T extends IAnimatedEntity> void sendAnimationMessage(T entity, Animation animation) {
		sent.add(animation);
		entity.setAnimation(animation);
	}
}
