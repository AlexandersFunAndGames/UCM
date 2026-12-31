package com.alexander.ucm.script.node;

import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.ValueType;

import java.util.Objects;
import java.util.function.BiConsumer;

import static com.alexander.ucm.script.ValueType.ANY;
import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.ENTITY_ID;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.STRING;

final class Logic {
	static void register(BiConsumer<String, NodeType> r) {
		r.accept("and", NodeType.value(BOOLEAN).in("a", BOOLEAN).in("b", BOOLEAN).build(a -> {
			BoolNode x = a.bool("a"), y = a.bool("b");
			return (BoolNode) c -> x.eval(c) && y.eval(c);
		}));
		r.accept("or", NodeType.value(BOOLEAN).in("a", BOOLEAN).in("b", BOOLEAN).build(a -> {
			BoolNode x = a.bool("a"), y = a.bool("b");
			return (BoolNode) c -> x.eval(c) || y.eval(c);
		}));
		r.accept("not", NodeType.value(BOOLEAN).in("value", BOOLEAN).build(a -> {
			BoolNode x = a.bool("value");
			return (BoolNode) c -> !x.eval(c);
		}));
		r.accept("exists", NodeType.value(BOOLEAN).in("value", ANY).build(a -> {
			ValueNode<?> x = a.value("value");
			return (BoolNode) c -> x.eval(c) != null;
		}));
		r.accept("mod_loaded", NodeType.value(BOOLEAN).in("mod", STRING).build(a -> {
			ValueNode<?> mod = a.value("mod");
			return (BoolNode) c -> PlatformHelper.getInstance().isModLoaded((String) mod.eval(c));
		}));
		r.accept("equals", NodeType.value(BOOLEAN).in("a", ANY).in("b", ANY).build(a -> {
			ValueType left = a.type("a"), right = a.type("b");
			if (left == NUMBER && right == NUMBER) {
				NumberNode x = a.number("a"), y = a.number("b");
				return (BoolNode) c -> x.eval(c) == y.eval(c);
			}
			if (left == BOOLEAN && right == BOOLEAN) {
				BoolNode x = a.bool("a"), y = a.bool("b");
				return (BoolNode) c -> x.eval(c) == y.eval(c);
			}
			// a text next to an entity id counts as one
			boolean ids = (left == ENTITY_ID || right == ENTITY_ID) && (left == ENTITY_ID || left == STRING) && (right == ENTITY_ID || right == STRING);
			ValueType as = ids ? ENTITY_ID : ANY;
			ValueNode<?> x = a.value("a", as), y = a.value("b", as);
			return (BoolNode) c -> Objects.equals(x.eval(c), y.eval(c));
		}));
		r.accept("less", compare((x, y) -> x < y));
		r.accept("less_equal", compare((x, y) -> x <= y));
		r.accept("greater", compare((x, y) -> x > y));
		r.accept("greater_equal", compare((x, y) -> x >= y));
	}

	private static NodeType compare(Comparison op) {
		return NodeType.value(BOOLEAN).in("a", NUMBER).in("b", NUMBER).build(a -> {
			NumberNode x = a.number("a"), y = a.number("b");
			return (BoolNode) c -> op.test(x.eval(c), y.eval(c));
		});
	}

	@FunctionalInterface
	private interface Comparison {
		boolean test(double a, double b);
	}
}
