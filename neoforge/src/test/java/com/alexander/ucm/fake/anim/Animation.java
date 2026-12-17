package com.alexander.ucm.fake.anim;

// same shape as the citadel, lionfish and llibrary Animation class
public class Animation {
	private final int duration;

	protected Animation(int duration) {
		this.duration = duration;
	}

	public static Animation create(int duration) {
		return new Animation(duration);
	}

	public int getID() {
		return 0;
	}

	public int getDuration() {
		return duration;
	}
}
