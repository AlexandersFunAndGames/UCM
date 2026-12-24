package com.alexander.ucm.anim;

import java.util.ArrayList;
import java.util.List;

public record Pass(long index, double from, double to) {
	// a tiny loop at a huge speed would never get through its tick
	private static final int MAX = 20;

	// from and to are seconds since it started playing
	public static List<Pass> between(Animation animation, double from, double to) {
		double length = animation.length();
		if (animation.loop() != Animation.Loop.LOOP || length <= 0) return List.of(new Pass(0, from, to));
		long first = (long) (Math.max(0, from) / length), last = (long) (Math.max(0, to) / length);
		List<Pass> passes = new ArrayList<>();
		// counts back from last, i++ would wrap when last is the highest long
		for (long back = Math.min(last - first, MAX); back >= 0; back--) {
			long i = last - back;
			passes.add(new Pass(i, from - i * length, to - i * length));
		}
		return passes;
	}
}
