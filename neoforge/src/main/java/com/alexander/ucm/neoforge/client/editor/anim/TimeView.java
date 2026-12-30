package com.alexander.ucm.neoforge.client.editor.anim;

import net.minecraft.util.Mth;

// which part of the animation the timeline shows, and where on the screen
final class TimeView {
	private static final float[] STEPS = {0.05F, 0.1F, 0.25F, 0.5F, 1, 2, 5, 10, 30, 60};
	// seconds across the lane at the closest zoom
	private static final float MIN_SPAN = 0.25F;

	private float left, width = 1, length = 1;
	private float zoom = 1, start;

	void span(float left, float width, float length) {
		this.left = left;
		this.width = width;
		this.length = length;
		zoom = Mth.clamp(zoom, 1, closest());
		scroll(0);
	}

	private float closest() {
		return Math.max(1, length / MIN_SPAN);
	}

	float start() {
		return start;
	}

	float end() {
		return start + length / zoom;
	}

	float scale() {
		return width / length * zoom;
	}

	float length() {
		return length;
	}

	boolean zoomed() {
		return zoom > 1;
	}

	float x(float time) {
		return left + (time - start) * scale();
	}

	float at(float x) {
		return start + (x - left) / scale();
	}

	boolean shows(float time) {
		return time >= start - 0.0005F && time <= end() + 0.0005F;
	}

	void zoom(float x, float notches) {
		float mouse = Mth.clamp(x, left, left + width), time = at(mouse);
		zoom = Mth.clamp(zoom * (float) Math.pow(1.25, notches), 1, closest());
		start = time - (mouse - left) / scale();
		scroll(0);
	}

	void scroll(float seconds) {
		start = Mth.clamp(start + seconds, 0, Math.max(0, length - length / zoom));
	}

	// scrolls only as far as it has to
	void reveal(float time) {
		start = Mth.clamp(start, time - length / zoom, time);
		scroll(0);
	}

	void fit() {
		zoom = 1;
		start = 0;
	}

	float step(float pixels) {
		for (float step : STEPS) if (step * scale() >= pixels) return step;
		return STEPS[STEPS.length - 1];
	}
}
