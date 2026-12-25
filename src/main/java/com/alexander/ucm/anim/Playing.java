package com.alexander.ucm.anim;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

public record Playing(Animation animation, long start, float speed, int fadeIn, int fadeOut, double stoppedAt, int stopFade,
	@Nullable ResourceLocation firstPerson, boolean model, boolean move, boolean lean, int number, double held, double until, @Nullable PlayRows rows, Map<String, Float> values) {
	public static final int MAX_SPEED = 100;

	public Playing(Animation animation, long start, float speed, int fadeIn, int fadeOut) {
		this(animation, start, speed, fadeIn, fadeOut, null, false, false, true, 0);
	}

	public Playing(Animation animation, long start, float speed, int fadeIn, int fadeOut, @Nullable ResourceLocation firstPerson,
		boolean model, boolean move, boolean lean, int number) {
		this(animation, start, speed, fadeIn, fadeOut, Double.POSITIVE_INFINITY, 0, firstPerson, model, move, lean, number, 0, 0, null, Map.of());
	}

	public Playing with(@Nullable PlayRows rows, Map<String, Float> values) {
		return new Playing(animation, start, speed, fadeIn, fadeOut, stoppedAt, stopFade, firstPerson, model, move, lean, number, held, until, rows, values);
	}

	public Playing stop(long now, int fade) {
		double at = now;
		if (stoppedAt != Double.POSITIVE_INFINITY) {
			if (!move || fade >= stopFade) return this;
			// the shorter fade starts at the same weight
			at -= Math.max(0, now - stoppedAt) * fade / stopFade;
		}
		return new Playing(animation, start, speed, fadeIn, fadeOut, at, fade, firstPerson, model, move, lean, number, held, until, rows, values);
	}

	// never more than one freeze behind, however often it hits
	public Playing freeze(double at, int ticks) {
		double shown = shown(at);
		return hold(shown, Math.max(Math.max(until, at), shown + ticks));
	}

	public Playing thaw() {
		return hold(0, 0);
	}

	// whole ticks, so it can land slightly past seconds
	public Playing jump(long now, double seconds) {
		long ticks = (long) Math.ceil((seconds - 5e-5) * 20 / speed);
		return new Playing(animation, now - ticks, speed, fadeIn, fadeOut, stoppedAt, stopFade, firstPerson, model, move, lean, number, 0, 0, rows, values);
	}

	private Playing hold(double held, double until) {
		return new Playing(animation, start, speed, fadeIn, fadeOut, stoppedAt, stopFade, firstPerson, model, move, lean, number, held, until, rows, values);
	}

	public List<Double> results() {
		return rows == null ? List.of() : rows.results();
	}

	@Nullable
	HitboxRow row(AnimationHitbox hitbox) {
		return rows == null ? hitbox.row() : rows.hitbox(hitbox.row().index());
	}

	public float tilt(float pitch) {
		return lean ? pitch : 0;
	}

	// stop fades still use real time
	public double shown(double now) {
		return frozen(now, held, until);
	}

	public int elapsed(long now) {
		return (int) Math.min(Integer.MAX_VALUE, now - start);
	}

	public float seconds(double now) {
		return seconds(animation, now);
	}

	public float seconds(Animation of, double now) {
		return of.wrap((float) (shown(now) - start) / 20 * speed);
	}

	public int lap(double now) {
		if (animation.loop() != Animation.Loop.LOOP || animation.length() <= 0) return 0;
		return (int) ((float) (shown(now) - start) / 20 * speed / animation.length());
	}

	public boolean firstPersonOnly() {
		return animation.id().equals(firstPerson);
	}

	// subtract before the float cast, floats are too coarse for old worlds' game time
	public float weight(double now) {
		float ticks = (float) (shown(now) - start);
		float weight = fadeIn > 0 ? smoothstep(Mth.clamp(ticks / fadeIn, 0, 1)) : 1;
		if (animation.loop() == Animation.Loop.ONCE) weight *= fadeOut(ticks - endTicks(), fadeOut);
		return now > stoppedAt ? weight * fadeOut((float) (now - stoppedAt), stopFade) : weight;
	}

	public boolean over(double now) {
		return now >= stoppedAt || animation.loop() == Animation.Loop.ONCE && shown(now) - start >= endTicks();
	}

	public boolean done(double now) {
		if (now >= stoppedAt + stopFade) return true;
		return animation.loop() == Animation.Loop.ONCE && shown(now) - start >= endTicks() + fadeOut;
	}

	public static double frozen(double now, double held, double until) {
		if (now <= held) return now;
		if (now <= until) return held;
		double behind = until - held;
		double left = 1 - (now - until) / Math.max(3, behind);
		return left > 0 ? now - behind * left : now;
	}

	private float endTicks() {
		return animation.length() * 20 / speed;
	}

	private static float fadeOut(float past, int fade) {
		if (past <= 0) return 1;
		return fade > 0 ? smoothstep(Math.max(0, 1 - past / fade)) : 0;
	}

	private static float smoothstep(float t) {
		return t * t * (3 - 2 * t);
	}
}
