package com.alexander.ucm.anim;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;

public record Playing(Animation animation, long start, float speed, int fadeIn, int fadeOut, double stoppedAt, int stopFade,
	@Nullable ResourceLocation firstPerson, boolean model, boolean move) {
	public Playing(Animation animation, long start, float speed, int fadeIn, int fadeOut) {
		this(animation, start, speed, fadeIn, fadeOut, null, false, false);
	}

	public Playing(Animation animation, long start, float speed, int fadeIn, int fadeOut, @Nullable ResourceLocation firstPerson, boolean model, boolean move) {
		this(animation, start, speed, fadeIn, fadeOut, Double.POSITIVE_INFINITY, 0, firstPerson, model, move);
	}

	public Playing stop(long now, int fade) {
		double at = now;
		if (stoppedAt != Double.POSITIVE_INFINITY) {
			if (!move || fade >= stopFade) return this;
			at -= Math.max(0, now - stoppedAt) * fade / stopFade;
		}
		return new Playing(animation, start, speed, fadeIn, fadeOut, at, fade, firstPerson, model, move);
	}

	public int elapsed(long now) {
		return (int) Math.min(Integer.MAX_VALUE, now - start);
	}

	public float seconds(double now) {
		return seconds(animation, now);
	}

	public float seconds(Animation of, double now) {
		return of.wrap((float) (now - start) / 20 * speed);
	}

	public boolean firstPersonOnly() {
		return animation.id().equals(firstPerson);
	}

	public float weight(double now) {
		float ticks = (float) (now - start);
		float weight = fadeIn > 0 ? smoothstep(Mth.clamp(ticks / fadeIn, 0, 1)) : 1;
		if (animation.loop() == Animation.Loop.ONCE) weight *= fadeOut(ticks - endTicks(), fadeOut);
		return now > stoppedAt ? weight * fadeOut((float) (now - stoppedAt), stopFade) : weight;
	}

	public boolean done(double now) {
		if (now >= stoppedAt + stopFade) return true;
		return animation.loop() == Animation.Loop.ONCE && now - start >= endTicks() + fadeOut;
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
