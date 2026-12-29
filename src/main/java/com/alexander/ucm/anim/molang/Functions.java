package com.alexander.ucm.anim.molang;

import net.minecraft.util.Mth;

import java.util.concurrent.ThreadLocalRandom;

final class Functions {
	// the count is a formula too and this runs every frame
	private static final int MAX_ROLLS = 1000;

	static int arity(String name) {
		return switch (name) {
			case "pi" -> 0;
			case "abs", "acos", "asin", "atan", "ceil", "cos", "exp", "floor", "hermite_blend", "ln", "min_angle", "round", "sin", "sqrt", "trunc" -> 1;
			case "atan2", "max", "min", "mod", "pow", "random", "random_integer" -> 2;
			case "clamp", "die_roll", "die_roll_integer", "lerp", "lerprotate" -> 3;
			default -> -1;
		};
	}

	static Expr make(String name, MolangNode[] args) {
		MolangNode x = args.length > 0 ? args[0] : null, y = args.length > 1 ? args[1] : null, z = args.length > 2 ? args[2] : null;
		return switch (name) {
			case "pi" -> c -> (float) Math.PI;
			case "abs" -> c -> Math.abs(x.eval(c));
			case "acos" -> c -> (float) Math.toDegrees(Math.acos(x.eval(c)));
			case "asin" -> c -> (float) Math.toDegrees(Math.asin(x.eval(c)));
			case "atan" -> c -> (float) Math.toDegrees(Math.atan(x.eval(c)));
			case "atan2" -> c -> (float) Math.toDegrees(Math.atan2(x.eval(c), y.eval(c)));
			case "ceil" -> c -> (float) Math.ceil(x.eval(c));
			case "clamp" -> c -> Mth.clamp(x.eval(c), y.eval(c), z.eval(c));
			case "cos" -> c -> (float) Math.cos(Math.toRadians(x.eval(c)));
			case "die_roll" -> c -> {
				float sum = 0;
				for (int i = rolls(x.eval(c)); i > 0; i--) sum += random(y.eval(c), z.eval(c));
				return sum;
			};
			case "die_roll_integer" -> c -> {
				float sum = 0;
				for (int i = rolls(x.eval(c)); i > 0; i--) sum += randomInteger(y.eval(c), z.eval(c));
				return sum;
			};
			case "exp" -> c -> (float) Math.exp(x.eval(c));
			case "floor" -> c -> (float) Math.floor(x.eval(c));
			case "hermite_blend" -> c -> {
				float t = x.eval(c);
				return t * t * (3 - 2 * t);
			};
			case "lerp" -> c -> Mth.lerp(z.eval(c), x.eval(c), y.eval(c));
			case "lerprotate" -> c -> Mth.rotLerp(z.eval(c), x.eval(c), y.eval(c));
			case "ln" -> c -> (float) Math.log(x.eval(c));
			case "max" -> c -> Math.max(x.eval(c), y.eval(c));
			case "min" -> c -> Math.min(x.eval(c), y.eval(c));
			case "min_angle" -> c -> Mth.wrapDegrees(x.eval(c));
			case "mod" -> c -> {
				float divisor = y.eval(c);
				return divisor == 0 ? 0 : x.eval(c) % divisor;
			};
			case "pow" -> c -> (float) Math.pow(x.eval(c), y.eval(c));
			case "random" -> c -> random(x.eval(c), y.eval(c));
			case "random_integer" -> c -> randomInteger(x.eval(c), y.eval(c));
			case "round" -> c -> Math.round(x.eval(c));
			case "sin" -> c -> (float) Math.sin(Math.toRadians(x.eval(c)));
			case "sqrt" -> c -> (float) Math.sqrt(x.eval(c));
			case "trunc" -> c -> {
				float value = x.eval(c);
				return value < 0 ? (float) Math.ceil(value) : (float) Math.floor(value);
			};
			default -> throw new IllegalArgumentException(name);
		};
	}

	private static int rolls(float count) {
		return (int) Math.min(count, MAX_ROLLS);
	}

	private static float random(float low, float high) {
		return low + ThreadLocalRandom.current().nextFloat() * (high - low);
	}

	private static float randomInteger(float a, float b) {
		int low = (int) Math.min(a, b), high = (int) Math.max(a, b);
		return ThreadLocalRandom.current().nextLong(low, high + 1L);
	}

	private Functions() {
	}
}
