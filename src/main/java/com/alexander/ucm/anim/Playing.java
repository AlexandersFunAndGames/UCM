package com.alexander.ucm.anim;

public record Playing(Animation animation, long start, float speed, int fadeIn, int fadeOut, long stoppedAt, int stopFade) {
	public Playing(Animation animation, long start, float speed, int fadeIn, int fadeOut) {
		this(animation, start, speed, fadeIn, fadeOut, Long.MAX_VALUE, 0);
	}

	public Playing stop(long now, int fade) {
		if (stoppedAt != Long.MAX_VALUE) return this;
		return new Playing(animation, start, speed, fadeIn, fadeOut, now, fade);
	}

	public int elapsed(long now) {
		return (int) Math.min(Integer.MAX_VALUE, now - start);
	}

	public float seconds(float now) {
		return animation.wrap((now - start) / 20 * speed);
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
