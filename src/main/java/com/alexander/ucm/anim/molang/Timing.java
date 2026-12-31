package com.alexander.ucm.anim.molang;

import com.alexander.ucm.anim.molang.MolangNode.Assign;
import com.alexander.ucm.anim.molang.MolangNode.Binary;
import com.alexander.ucm.anim.molang.MolangNode.Call;
import com.alexander.ucm.anim.molang.MolangNode.Coalesce;
import com.alexander.ucm.anim.molang.MolangNode.Negate;
import com.alexander.ucm.anim.molang.MolangNode.Not;
import com.alexander.ucm.anim.molang.MolangNode.Num;
import com.alexander.ucm.anim.molang.MolangNode.Query;
import com.alexander.ucm.anim.molang.MolangNode.Ternary;
import com.alexander.ucm.anim.molang.MolangNode.Variable;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// periods is null when it never repeats, read is a variable left over from the frame before
public record Timing(double slope, @Nullable List<Double> periods, boolean jumps, @Nullable String read) {
	private static final Timing STILL = new Timing(0, List.of(), false, null);
	private static final Timing NEVER = new Timing(0, null, false, null);

	static Timing of(Molang molang, MolangContext context) {
		Map<String, Timing> assigned = new HashMap<>();
		List<MolangNode> statements = molang.statements();
		for (int i = 0; i < statements.size(); i++) {
			MolangNode statement = statements.get(i);
			if (molang.returns(i)) return of(statement, assigned, context);
			if (statement instanceof Assign assign) assigned.put(assign.target().text(), of(assign.value(), assigned, context));
			// constants get folded by running them, so variables need their values
			statement.eval(context);
		}
		return STILL;
	}

	private static Timing of(MolangNode node, Map<String, Timing> assigned, MolangContext context) {
		return switch (node) {
			case Num num -> STILL;
			case Query query -> new Timing(1, List.of(), false, null);
			case Variable variable -> variable(variable, assigned);
			case Coalesce coalesce -> {
				if (!(coalesce.left() instanceof Variable variable)) yield of(coalesce.left(), assigned, context);
				if (variable.temp() && !assigned.containsKey(variable.text())) yield of(coalesce.right(), assigned, context);
				yield variable(variable, assigned);
			}
			case Negate negate -> of(negate.value(), assigned, context).times(-1);
			case Not not -> around(true, of(not.value(), assigned, context));
			case Assign assign -> of(assign.value(), assigned, context);
			case Ternary ternary -> around(true, of(ternary.condition(), assigned, context), of(ternary.yes(), assigned, context),
				ternary.no() == null ? STILL : of(ternary.no(), assigned, context));
			case Binary binary -> binary(binary, assigned, context);
			case Call call -> call(call, assigned, context);
		};
	}

	private static Timing variable(Variable variable, Map<String, Timing> assigned) {
		Timing known = assigned.get(variable.text());
		if (known != null) return known;
		return variable.temp() ? STILL : new Timing(0, null, false, variable.text());
	}

	private static Timing binary(Binary binary, Map<String, Timing> assigned, MolangContext context) {
		Timing left = of(binary.left(), assigned, context), right = of(binary.right(), assigned, context);
		boolean known = left.periods != null && right.periods != null;
		return switch (binary.operator()) {
			case ADD -> known ? left.plus(right, left.slope + right.slope) : around(false, left, right);
			case SUBTRACT -> known ? left.plus(right, left.slope - right.slope) : around(false, left, right);
			case MULTIPLY -> {
				if (known && right.still()) yield left.times(binary.right().eval(context));
				if (known && left.still()) yield right.times(binary.left().eval(context));
				yield around(false, left, right);
			}
			case DIVIDE -> {
				if (!known || !right.still()) yield around(false, left, right);
				float divisor = binary.right().eval(context);
				yield left.times(divisor == 0 ? 0 : 1.0 / divisor);
			}
			default -> around(true, left, right);
		};
	}

	private static Timing call(Call call, Map<String, Timing> assigned, MolangContext context) {
		Timing[] args = call.args().stream().map(arg -> of(arg, assigned, context)).toArray(Timing[]::new);
		return switch (call.name()) {
			case "sin", "cos" -> args[0].repeating(360, args[0].jumps);
			case "mod" -> {
				if (args[1].periods == null || !args[1].still()) yield around(true, args);
				float divisor = call.args().get(1).eval(context);
				yield divisor == 0 ? STILL : args[0].repeating(Math.abs(divisor), true);
			}
			case "floor", "ceil", "round", "trunc", "min_angle" -> around(true, args);
			default -> around(false, args);
		};
	}

	private boolean still() {
		return slope == 0 && periods != null && periods.isEmpty();
	}

	private Timing times(double factor) {
		return periods == null ? this : new Timing(slope * factor, periods, jumps, null);
	}

	private Timing plus(Timing other, double sum) {
		List<Double> all = new ArrayList<>(periods);
		all.addAll(other.periods);
		return new Timing(sum, all, jumps || other.jumps, null);
	}

	// what goes into it wraps around every so often
	private Timing repeating(double every, boolean jumpy) {
		if (periods == null) return this;
		List<Double> all = new ArrayList<>(periods);
		if (slope != 0) all.add(every / Math.abs(slope));
		return new Timing(0, all, jumpy, null);
	}

	// anything can happen to values that repeat, but not to the time itself
	private static Timing around(boolean jumpy, Timing... parts) {
		Timing all = STILL;
		for (Timing part : parts) {
			if (part.periods == null) return part;
			if (part.slope != 0) return NEVER;
			all = all.plus(part, 0);
		}
		return new Timing(0, all.periods, all.jumps || jumpy && !all.periods.isEmpty(), null);
	}
}
