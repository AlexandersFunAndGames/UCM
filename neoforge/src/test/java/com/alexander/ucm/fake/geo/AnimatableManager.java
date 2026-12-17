package com.alexander.ucm.fake.geo;

import java.util.Map;

public class AnimatableManager {
	private final Map<String, AnimationController> controllers;

	public AnimatableManager(Map<String, AnimationController> controllers) {
		this.controllers = controllers;
	}

	public Map<String, AnimationController> getAnimationControllers() {
		return controllers;
	}
}
