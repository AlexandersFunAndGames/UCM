package com.alexander.ucm.fake.geo;

import java.util.HashMap;
import java.util.Map;

public class AnimationController {
	protected final Map<String, Object> triggerableAnimations = new HashMap<>();
	private final String name;

	public AnimationController(String name) {
		this.name = name;
	}

	public String getName() {
		return name;
	}

	public void triggerableAnim(String anim) {
		triggerableAnimations.put(anim, new Object());
	}
}
