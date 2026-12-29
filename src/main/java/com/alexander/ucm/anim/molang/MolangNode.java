package com.alexander.ucm.anim.molang;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

public sealed interface MolangNode {
	float eval(MolangContext context);

	String text();

	// higher binds tighter
	default int precedence() {
		return 9;
	}

	default String text(int min) {
		return precedence() < min ? "(" + text() + ")" : text();
	}

	// an else written after this would end up inside it
	default boolean takesElse() {
		return false;
	}

	// word is true or false when it was written that way
	record Num(float value, @Nullable String word) implements MolangNode {
		@Override
		public float eval(MolangContext c) {
			return value;
		}

		@Override
		public String text() {
			if (word != null) return word;
			// too many digits for a float, so write too many again
			if (Float.isInfinite(value)) return (value < 0 ? "-1" : "1") + "0".repeat(39);
			return new BigDecimal(Float.toString(value)).stripTrailingZeros().toPlainString();
		}
	}

	record Query(String name, Expr code) implements MolangNode {
		@Override
		public float eval(MolangContext c) {
			Float test = c.tests.get(name);
			return test != null ? test : code.eval(c);
		}

		@Override
		public String text() {
			return "q." + name;
		}

		@Override
		public boolean equals(Object o) {
			return o instanceof Query query && name.equals(query.name);
		}

		@Override
		public int hashCode() {
			return name.hashCode();
		}
	}

	record Variable(boolean temp, String name, int slot) implements MolangNode {
		@Override
		public float eval(MolangContext c) {
			float value = get(c);
			return Float.isNaN(value) ? 0 : value;
		}

		boolean assigned(MolangContext c) {
			return !Float.isNaN(get(c));
		}

		private float get(MolangContext c) {
			Float given = temp ? null : c.values.get(name);
			return given == null ? values(c)[slot] : given;
		}

		void set(MolangContext c, float value) {
			values(c)[slot] = value;
		}

		private float[] values(MolangContext c) {
			return temp ? c.variables() : c.globals();
		}

		@Override
		public String text() {
			return (temp ? "t." : "v.") + name;
		}
	}

	record Call(String name, List<MolangNode> args, Expr code) implements MolangNode {
		@Override
		public float eval(MolangContext c) {
			return code.eval(c);
		}

		@Override
		public String text() {
			if (args.isEmpty()) return "math." + name;
			return "math." + name + "(" + args.stream().map(MolangNode::text).collect(Collectors.joining(", ")) + ")";
		}

		@Override
		public boolean equals(Object o) {
			return o instanceof Call call && name.equals(call.name) && args.equals(call.args);
		}

		@Override
		public int hashCode() {
			return Objects.hash(name, args);
		}
	}

	record Negate(MolangNode value) implements MolangNode {
		@Override
		public float eval(MolangContext c) {
			return -value.eval(c);
		}

		@Override
		public String text() {
			return "-" + value.text(precedence());
		}

		@Override
		public int precedence() {
			return 8;
		}
	}

	record Not(MolangNode value) implements MolangNode {
		@Override
		public float eval(MolangContext c) {
			return value.eval(c) == 0 ? 1 : 0;
		}

		@Override
		public String text() {
			return "!" + value.text(precedence());
		}

		@Override
		public int precedence() {
			return 8;
		}
	}

	enum Operator {
		OR("||", 2),
		AND("&&", 3),
		EQUAL("==", 4),
		NOT_EQUAL("!=", 4),
		LESS("<", 5),
		MORE(">", 5),
		AT_MOST("<=", 5),
		AT_LEAST(">=", 5),
		ADD("+", 6),
		SUBTRACT("-", 6),
		MULTIPLY("*", 7),
		DIVIDE("/", 7);

		private final String text;
		private final int precedence;

		Operator(String text, int precedence) {
			this.text = text;
			this.precedence = precedence;
		}

		public String text() {
			return text;
		}

		public int precedence() {
			return precedence;
		}
	}

	record Binary(Operator operator, MolangNode left, MolangNode right) implements MolangNode {
		@Override
		public float eval(MolangContext c) {
			return switch (operator) {
				case OR -> left.eval(c) != 0 || right.eval(c) != 0 ? 1 : 0;
				case AND -> left.eval(c) != 0 && right.eval(c) != 0 ? 1 : 0;
				case EQUAL -> left.eval(c) == right.eval(c) ? 1 : 0;
				case NOT_EQUAL -> left.eval(c) != right.eval(c) ? 1 : 0;
				case LESS -> left.eval(c) < right.eval(c) ? 1 : 0;
				case MORE -> left.eval(c) > right.eval(c) ? 1 : 0;
				case AT_MOST -> left.eval(c) <= right.eval(c) ? 1 : 0;
				case AT_LEAST -> left.eval(c) >= right.eval(c) ? 1 : 0;
				case ADD -> left.eval(c) + right.eval(c);
				case SUBTRACT -> left.eval(c) - right.eval(c);
				case MULTIPLY -> left.eval(c) * right.eval(c);
				case DIVIDE -> {
					float divisor = right.eval(c);
					yield divisor == 0 ? 0 : left.eval(c) / divisor;
				}
			};
		}

		@Override
		public String text() {
			return left.text(precedence()) + " " + operator.text() + " " + right.text(precedence() + 1);
		}

		@Override
		public int precedence() {
			return operator.precedence();
		}
	}

	record Ternary(MolangNode condition, MolangNode yes, @Nullable MolangNode no) implements MolangNode {
		@Override
		public float eval(MolangContext c) {
			if (condition.eval(c) != 0) return yes.eval(c);
			return no == null ? 0 : no.eval(c);
		}

		@Override
		public String text() {
			String start = condition.text(precedence() + 1) + " ? ";
			if (no == null) return start + yes.text(precedence());
			return start + (yes.takesElse() ? "(" + yes.text() + ")" : yes.text(precedence())) + " : " + no.text(precedence());
		}

		@Override
		public int precedence() {
			return 1;
		}

		@Override
		public boolean takesElse() {
			return no == null || no.takesElse();
		}
	}

	// only a variable on the left can be missing, anything else keeps right just for text()
	record Coalesce(MolangNode left, MolangNode right) implements MolangNode {
		@Override
		public float eval(MolangContext c) {
			if (left instanceof Variable variable && !variable.assigned(c)) return right.eval(c);
			return left.eval(c);
		}

		@Override
		public String text() {
			return left.text(precedence() + 1) + " ?? " + right.text(precedence());
		}

		@Override
		public int precedence() {
			return 0;
		}
	}

	record Assign(Variable target, MolangNode value) implements MolangNode {
		@Override
		public float eval(MolangContext c) {
			float result = value.eval(c);
			if (!Float.isFinite(result)) result = 0;
			target.set(c, result);
			return result;
		}

		@Override
		public String text() {
			return target.text() + " = " + value.text();
		}

		@Override
		public int precedence() {
			return -1;
		}
	}
}
