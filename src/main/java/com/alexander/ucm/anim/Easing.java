package com.alexander.ucm.anim;

import net.minecraft.util.Mth;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public enum Easing {
	LINEAR(Shape.IN, (t, arg) -> t),
	STEP(Shape.IN, Easing::step),
	// Animation.Channel samples this one with its own spline
	CATMULLROM(Shape.IN, (t, arg) -> t),
	EASE_IN_SINE(Shape.IN, Easing::sine),
	EASE_OUT_SINE(Shape.OUT, Easing::sine),
	EASE_IN_OUT_SINE(Shape.IN_OUT, Easing::sine),
	EASE_IN_QUAD(Shape.IN, (t, arg) -> t * t),
	EASE_OUT_QUAD(Shape.OUT, (t, arg) -> t * t),
	EASE_IN_OUT_QUAD(Shape.IN_OUT, (t, arg) -> t * t),
	EASE_IN_CUBIC(Shape.IN, (t, arg) -> t * t * t),
	EASE_OUT_CUBIC(Shape.OUT, (t, arg) -> t * t * t),
	EASE_IN_OUT_CUBIC(Shape.IN_OUT, (t, arg) -> t * t * t),
	EASE_IN_QUART(Shape.IN, (t, arg) -> t * t * t * t),
	EASE_OUT_QUART(Shape.OUT, (t, arg) -> t * t * t * t),
	EASE_IN_OUT_QUART(Shape.IN_OUT, (t, arg) -> t * t * t * t),
	EASE_IN_QUINT(Shape.IN, (t, arg) -> t * t * t * t * t),
	EASE_OUT_QUINT(Shape.OUT, (t, arg) -> t * t * t * t * t),
	EASE_IN_OUT_QUINT(Shape.IN_OUT, (t, arg) -> t * t * t * t * t),
	EASE_IN_EXPO(Shape.IN, Easing::expo),
	EASE_OUT_EXPO(Shape.OUT, Easing::expo),
	EASE_IN_OUT_EXPO(Shape.IN_OUT, Easing::expo),
	EASE_IN_CIRC(Shape.IN, Easing::circ),
	EASE_OUT_CIRC(Shape.OUT, Easing::circ),
	EASE_IN_OUT_CIRC(Shape.IN_OUT, Easing::circ),
	EASE_IN_BACK(Shape.IN, Easing::back),
	EASE_OUT_BACK(Shape.OUT, Easing::back),
	EASE_IN_OUT_BACK(Shape.IN_OUT, Easing::back),
	EASE_IN_ELASTIC(Shape.IN, Easing::elastic),
	EASE_OUT_ELASTIC(Shape.OUT, Easing::elastic),
	EASE_IN_OUT_ELASTIC(Shape.IN_OUT, Easing::elastic),
	EASE_IN_BOUNCE(Shape.IN, Easing::bounce),
	EASE_OUT_BOUNCE(Shape.OUT, Easing::bounce),
	EASE_IN_OUT_BOUNCE(Shape.IN_OUT, Easing::bounce);

	private static final Map<String, Easing> BY_NAME = new HashMap<>();

	static {
		for (Easing easing : values()) BY_NAME.put(easing.name().replace("_", "").toLowerCase(Locale.ROOT), easing);
		BY_NAME.put("none", LINEAR);
	}

	public enum Shape {
		IN, OUT, IN_OUT
	}

	private interface Curve {
		float at(float t, float arg);
	}

	private final Shape shape;
	private final Curve curve;

	Easing(Shape shape, Curve curve) {
		this.shape = shape;
		this.curve = curve;
	}

	@Nullable
	public static Easing byName(String name) {
		return BY_NAME.get(name.toLowerCase(Locale.ROOT));
	}

	public Shape shape() {
		return shape;
	}

	public float apply(float t, float arg) {
		return switch (shape) {
			case IN -> curve.at(t, arg);
			case OUT -> 1 - curve.at(1 - t, arg);
			case IN_OUT -> t < 0.5F ? curve.at(t * 2, arg) / 2 : 1 - curve.at((1 - t) * 2, arg) / 2;
		};
	}

	private static float step(float t, float arg) {
		int steps = Float.isNaN(arg) ? 2 : (int) arg;
		return Math.min(Mth.floor(t * steps), steps - 1) / (float) steps;
	}

	private static float sine(float t, float arg) {
		return 1 - (float) Math.cos(t * Math.PI / 2);
	}

	private static float expo(float t, float arg) {
		return (float) Math.pow(2, 10 * (t - 1));
	}

	private static float circ(float t, float arg) {
		return 1 - Mth.sqrt(1 - t * t);
	}

	private static float back(float t, float arg) {
		float overshoot = Float.isNaN(arg) ? 1.70158F : arg * 1.70158F;
		return t * t * ((overshoot + 1) * t - overshoot);
	}

	private static float elastic(float t, float arg) {
		float bounces = Float.isNaN(arg) ? 1 : arg;
		float cos = (float) Math.cos(t * Math.PI / 2);
		return 1 - cos * cos * cos * (float) Math.cos(t * bounces * Math.PI);
	}

	private static float bounce(float t, float arg) {
		float n = Float.isNaN(arg) ? 0.5F : arg;
		float one = 121F / 16 * t * t;
		float two = 121F / 4 * n * square(t - 6F / 11) + 1 - n;
		float three = 121 * n * n * square(t - 9F / 11) + 1 - n * n;
		float four = 484 * n * n * n * square(t - 10.5F / 11) + 1 - n * n * n;
		return Math.min(Math.min(one, two), Math.min(three, four));
	}

	private static float square(float x) {
		return x * x;
	}
}
