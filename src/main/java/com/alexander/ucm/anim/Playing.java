package com.alexander.ucm.anim;

import com.alexander.ucm.move.Moves;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public record Playing(Animation animation, long start, float speed, int fadeIn, int fadeOut, double stoppedAt, int stopFade,
	@Nullable ResourceLocation firstPerson, boolean model, boolean move, boolean lean, int number, double ends, double held, double until,
	@Nullable PlayRows rows, Map<String, Float> values, boolean late) {
	public static final int MAX_SPEED = 100;
	// the number of every charging animation, no attack or play counts up to it
	public static final int CHARGING = Integer.MAX_VALUE;

	public Playing(Animation animation, long start, float speed, int fadeIn, int fadeOut) {
		this(animation, start, speed, fadeIn, fadeOut, null, false, false, true, 0);
	}

	public Playing(Animation animation, long start, float speed, int fadeIn, int fadeOut, @Nullable ResourceLocation firstPerson,
		boolean model, boolean move, boolean lean, int number) {
		this(animation, start, speed, fadeIn, fadeOut, Double.POSITIVE_INFINITY, 0, firstPerson, model, move, lean, number, Double.POSITIVE_INFINITY, 0, 0, null, Map.of(), number < 0);
	}

	public static Playing charging(Animation animation, long start, Moves.View view) {
		return new Playing(animation, start, 1, 3, 3, view.animation(), view.model(), false, true, CHARGING);
	}

	public Playing with(@Nullable PlayRows rows, Map<String, Float> values) {
		return new Playing(animation, start, speed, fadeIn, fadeOut, stoppedAt, stopFade, firstPerson, model, move, lean, number, ends, held, until, rows, values, late);
	}

	public Playing lasting(double ticks) {
		return new Playing(animation, start, speed, fadeIn, fadeOut, stoppedAt, stopFade, firstPerson, model, move, lean, number, start + ticks, held, until, rows, values, late);
	}

	public static double ticks(double seconds) {
		return Math.max(1, Math.rint(seconds * 20));
	}

	public Playing stop(double now, int fade) {
		double at = now;
		if (stoppedAt != Double.POSITIVE_INFINITY) {
			if (!move || fade >= stopFade) return this;
			// the shorter fade starts at the same weight
			at -= Math.max(0, now - stoppedAt) * fade / stopFade;
		}
		return new Playing(animation, start, speed, fadeIn, fadeOut, at, fade, firstPerson, model, move, lean, number, ends, held, until, rows, values, late);
	}

	// never more than one freeze behind, however often it hits
	public Playing freeze(double at, double ticks) {
		double shown = shown(at);
		return hold(shown, Math.max(Math.max(until, at), shown + ticks));
	}

	public Playing thaw() {
		return hold(0, 0);
	}

	// whole ticks, so it can land slightly past seconds
	public Playing jump(long now, double seconds) {
		long ticks = (long) Math.ceil((seconds - 5e-5) * 20 / speed);
		return new Playing(animation, now - ticks, speed, fadeIn, fadeOut, stoppedAt, stopFade, firstPerson, model, move, lean, number, ends, 0, 0, rows,
			counted(now - ticks - start), late);
	}

	// the player's client hears of it a round trip late
	Playing told(boolean late) {
		return new Playing(animation, start, speed, fadeIn, fadeOut, stoppedAt, stopFade, firstPerson, model, move, lean, number, ends, held, until, rows, values, late);
	}

	private Playing hold(double held, double until) {
		return new Playing(animation, start, speed, fadeIn, fadeOut, stoppedAt, stopFade, firstPerson, model, move, lean, number, ends, held, until, rows, values, late);
	}

	// $held of a charge counts up from what it started with, so nobody has to send it again
	public Map<String, Float> values(double now) {
		return counted(Math.min(now, stoppedAt) - start);
	}

	private Map<String, Float> counted(double ticks) {
		if (number != CHARGING || !values.containsKey("held")) return values;
		Map<String, Float> counted = new HashMap<>(values);
		counted.merge("held", (float) ticks, Float::sum);
		return counted;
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

	// a first person file that plays once starts over with each lap
	public float seconds(Animation of, double now) {
		float seconds = (float) (shown(now) - start) / 20 * speed;
		return of.wrap(animation.loop() == Animation.Loop.LOOP && of.loop() == Animation.Loop.ONCE ? animation.wrap(seconds) : seconds);
	}

	public double endSeconds() {
		return (ends - start) * speed / 20 + 1e-4;
	}

	public List<Pass> passes(double from, double to) {
		double end = endSeconds();
		if (from > end) return List.of();
		List<Pass> passes = Pass.between(animation, from, Math.min(to, end));
		// the next lap would start on the very tick the duration runs out
		return to >= end && passes.size() > 1 && passes.getLast().to() < 2e-4 ? passes.subList(0, passes.size() - 1) : passes;
	}

	// false when the duration cuts its last lap off before that
	public boolean endsPast(double seconds) {
		return passes(0, endSeconds()).getLast().to() >= seconds;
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
		float left = fadeOut((float) (now - ends), fadeOut);
		if (animation.loop() == Animation.Loop.ONCE) left = Math.min(left, fadeOut(ticks - endTicks(), fadeOut));
		weight *= left;
		return now > stoppedAt ? weight * fadeOut((float) (now - stoppedAt), stopFade) : weight;
	}

	public boolean over(double now) {
		return now >= stoppedAt || now >= ends || animation.loop() == Animation.Loop.ONCE && shown(now) - start >= endTicks();
	}

	public boolean done(double now) {
		if (now >= stoppedAt + stopFade || now >= ends + fadeOut) return true;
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
