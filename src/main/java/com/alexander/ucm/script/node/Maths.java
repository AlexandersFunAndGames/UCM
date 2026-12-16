package com.alexander.ucm.script.node;

import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NumberNode;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;
import java.util.function.DoubleBinaryOperator;

import static com.alexander.ucm.script.ValueType.NUMBER;

final class Maths {
	static void register(BiConsumer<String, NodeType> r) {
		r.accept("add", binary((x, y) -> x + y));
		r.accept("subtract", binary((x, y) -> x - y));
		r.accept("multiply", binary((x, y) -> x * y));
		r.accept("divide", binary((x, y) -> x / y));
		// floored mod, -1 mod 3 is 2 like you'd want for cycles
		r.accept("modulo", binary((x, y) -> x - Math.floor(x / y) * y));
		r.accept("min", binary(Math::min));
		r.accept("max", binary(Math::max));
		r.accept("abs", NodeType.value(NUMBER).in("value", NUMBER).build(a -> {
			NumberNode x = a.number("value");
			return (NumberNode) c -> Math.abs(x.eval(c));
		}));
		r.accept("clamp", NodeType.value(NUMBER).in("value", NUMBER).in("min", NUMBER).in("max", NUMBER).build(a -> {
			NumberNode x = a.number("value"), min = a.number("min"), max = a.number("max");
			return (NumberNode) c -> Math.max(min.eval(c), Math.min(max.eval(c), x.eval(c)));
		}));
		r.accept("random", NodeType.value(NUMBER).in("min", NUMBER, 0).in("max", NUMBER, 1).build(a -> {
			NumberNode min = a.number("min"), max = a.number("max");
			return (NumberNode) c -> {
				double low = min.eval(c);
				return low + ThreadLocalRandom.current().nextDouble() * (max.eval(c) - low);
			};
		}));
	}

	private static NodeType binary(DoubleBinaryOperator op) {
		return NodeType.value(NUMBER).in("a", NUMBER).in("b", NUMBER).build(a -> {
			NumberNode x = a.number("a"), y = a.number("b");
			return (NumberNode) c -> op.applyAsDouble(x.eval(c), y.eval(c));
		});
	}
}
