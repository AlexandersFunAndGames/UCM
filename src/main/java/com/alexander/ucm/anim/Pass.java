package com.alexander.ucm.anim;

import java.util.ArrayList;
import java.util.List;

public record Pass(long index, double from, double to) {
	// a tiny loop at a huge speed would never get through its tick
	private static final int MAX = 20;

	public static List<Pass> between(Animation animation, double from, double to) {
		double length = animation.length();
		if (animation.loop() != Animation.Loop.LOOP || length <= 0) return List.of(new Pass(0, from, to));
		long last = (long) (to / length);
		List<Pass> passes = new ArrayList<>();
		for (long i = Math.max((long) (Math.max(0, from) / length), last - MAX); i <= last; i++) passes.add(new Pass(i, from - i * length, to - i * length));
		return passes;
	}
}
