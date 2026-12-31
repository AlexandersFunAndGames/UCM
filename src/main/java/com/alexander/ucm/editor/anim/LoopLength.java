package com.alexander.ucm.editor.anim;

import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.anim.molang.Molang;
import com.alexander.ucm.anim.molang.MolangContext;
import com.alexander.ucm.anim.molang.Timing;
import com.alexander.ucm.script.Where;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

public final class LoopLength {
	private static final float LONGEST = 60;
	private static final float SHORTEST = 0.05F;
	// how far periods can be apart and still count as lining up
	private static final double SLACK = 0.0005;
	// shortest part of a period that gets tried
	private static final int PARTS = 12;
	private static final float JUMP = 0.0002F;

	public record Formula(String bone, Kind kind, String text) {
	}

	public enum Problem {
		CONSTANT, READS, NEVER, TOGETHER, TOO_LONG
	}

	public record Fit(float seconds, @Nullable Problem problem, @Nullable Formula formula, @Nullable String read) {
		private static Fit refused(Problem problem, @Nullable Formula formula) {
			return new Fit(Float.NaN, problem, formula, null);
		}
	}

	// keyed is where the last keyframe or row ends, which the length has to reach
	public static Fit of(ResourceLocation file, List<Formula> formulas, float keyed) {
		List<Wave> waves = new ArrayList<>();
		double period = 0;
		boolean jumps = false;
		for (Formula formula : formulas) {
			Molang molang = Molang.compile(formula.text, new Where(file, "value"));
			String read = otherThanTime(molang);
			if (read != null) return new Fit(Float.NaN, Problem.READS, formula, read);
			Timing timing = molang.timing();
			if (timing.read() != null) return new Fit(Float.NaN, Problem.READS, formula, timing.read());
			// a turn that keeps going looks the same every 360 degrees
			boolean turns = timing.slope() != 0;
			if (timing.periods() == null || turns && formula.kind != Kind.ROTATION) return Fit.refused(Problem.NEVER, formula);
			double own = turns ? 360 / Math.abs(timing.slope()) : 0;
			for (double part : timing.periods()) own = together(own, part);
			if (own == 0) continue;
			if (Double.isNaN(own) || own > LONGEST + SLACK) return Fit.refused(Problem.NEVER, formula);
			period = together(period, own);
			if (Double.isNaN(period)) return Fit.refused(Problem.TOGETHER, formula);
			jumps |= timing.jumps();
			waves.add(Wave.of(molang, turns, (float) own));
		}
		if (waves.isEmpty()) return Fit.refused(Problem.CONSTANT, null);

		// abs(sin) and the like are back sooner than what goes into them
		for (int part = PARTS; part > 1; part--) {
			if (repeats(waves, (float) period, (float) (period / part))) {
				period /= part;
				break;
			}
		}
		int times = Math.max(1, (int) Math.ceil(Math.max(keyed, SHORTEST) / period - 0.001));
		float length = (float) (period * times), rounded = Math.round(length * 1000) / 1000F;
		if (rounded > LONGEST) return Fit.refused(Problem.TOO_LONG, null);
		// rounding would move a jump to the other side of the loop
		boolean round = rounded != length && !jumps && repeats(waves, (float) period, rounded);
		return new Fit(round ? rounded : length, null, null, null);
	}

	@Nullable
	private static String otherThanTime(Molang molang) {
		for (String query : molang.queries()) {
			if (!query.equals("anim_time")) return "q." + query;
		}
		if (!molang.reads().isEmpty()) return "v." + molang.reads().iterator().next();
		String text = molang.text();
		if (text.contains("math.random")) return "math.random";
		return text.contains("math.die_roll") ? "math.die_roll" : null;
	}

	// the first time both are back at the start, NaN if that takes too long. 0 is no period yet
	private static double together(double a, double b) {
		double step = a == 0 ? b : a;
		for (int i = 1; i * step <= LONGEST + SLACK; i++) {
			if (Math.abs(Math.IEEEremainder(i * step, b)) < SLACK) return i * step;
		}
		return Double.NaN;
	}

	private static boolean repeats(List<Wave> waves, float span, float shift) {
		int samples = Mth.clamp((int) (span * 100), 500, 3000);
		for (int i = 0; i < samples; i++) {
			// off center so they rarely land right on a jump
			float time = (i + 0.37F) * span / samples;
			for (Wave wave : waves) {
				if (!wave.same(time, time + shift)) return false;
			}
		}
		return true;
	}

	private record Wave(Molang molang, MolangContext context, boolean turns, float tolerance) {
		private static Wave of(Molang molang, boolean turns, float period) {
			MolangContext context = new MolangContext();
			float low = Float.MAX_VALUE, high = -Float.MAX_VALUE;
			for (int i = 0; i < 200; i++) {
				context.animTime = i * period / 200;
				float value = molang.eval(context);
				low = Math.min(low, value);
				high = Math.max(high, value);
			}
			return new Wave(molang, context, turns, turns ? 0.05F : Math.max(1e-4F, (high - low) * 0.002F));
		}

		private float at(float time) {
			context.animTime = time;
			return molang.eval(context);
		}

		private boolean matches(float value, float time) {
			float off = at(time) - value;
			return Math.abs(turns ? Mth.wrapDegrees(off) : off) <= tolerance;
		}

		// a jump landing a rounding error away is no difference
		private boolean same(float first, float second) {
			float value = at(first);
			if (matches(value, second) || matches(value, second - JUMP) || matches(value, second + JUMP)) return true;
			value = at(second);
			return matches(value, first - JUMP) || matches(value, first + JUMP);
		}
	}

	private LoopLength() {
	}
}
