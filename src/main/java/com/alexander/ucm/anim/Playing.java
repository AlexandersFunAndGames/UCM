package com.alexander.ucm.anim;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;

public record Playing(Animation animation, long start, float speed, int fadeIn, int fadeOut, long stoppedAt, int stopFade,
	@Nullable ResourceLocation firstPerson, boolean model) {
	public Playing(Animation animation, long start, float speed, int fadeIn, int fadeOut) {
		this(animation, start, speed, fadeIn, fadeOut, null, false);
	}

	public Playing(Animation animation, long start, float speed, int fadeIn, int fadeOut, @Nullable ResourceLocation firstPerson, boolean model) {
		this(animation, start, speed, fadeIn, fadeOut, Long.MAX_VALUE, 0, firstPerson, model);
	}

	public Playing stop(long now, int fade) {
		if (stoppedAt != Long.MAX_VALUE) return this;
		return new Playing(animation, start, speed, fadeIn, fadeOut, now, fade, firstPerson, model);
	}

	public int elapsed(long now) {
		return (int) Math.min(Integer.MAX_VALUE, now - start);
	}

	public float seconds(float now) {
		return seconds(animation, now);
	}

	public float seconds(Animation of, float now) {
		return of.wrap((now - start) / 20 * speed);
	}

	public boolean firstPersonOnly() {
		return animation.id().equals(firstPerson);
	}

	public float weight(float now) {
		float ticks = now - start;
		float weight = fadeIn > 0 ? Math.min(1, ticks / fadeIn) : 1;
		if (animation.loop() == Animation.Loop.ONCE) weight *= fadeOut(ticks - endTicks(), fadeOut);
		return now > stoppedAt ? weight * fadeOut(now - stoppedAt, stopFade) : weight;
	}

	public boolean done(float now) {
		if (now >= stoppedAt + stopFade) return true;
		return animation.loop() == Animation.Loop.ONCE && now - start >= endTicks() + fadeOut;
	}

	private float endTicks() {
		return animation.length() * 20 / speed;
	}

	private static float fadeOut(float past, int fade) {
		if (past <= 0) return 1;
		return fade > 0 ? Math.max(0, 1 - past / fade) : 0;
	}
}
