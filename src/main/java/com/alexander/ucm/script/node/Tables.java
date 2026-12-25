package com.alexander.ucm.script.node;

import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.Node;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Args;
import com.alexander.ucm.store.Table;
import net.minecraft.nbt.CompoundTag;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.DoubleBinaryOperator;

import static com.alexander.ucm.script.ValueType.ANY;
import static com.alexander.ucm.script.ValueType.ENTITY;
import static com.alexander.ucm.script.ValueType.ITEM_STACK;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.STRING;

final class Tables {
	static void register(BiConsumer<String, NodeType> r) {
		r.accept("lookup", NodeType.value(ANY).id("table", IdKind.TABLE).in("of", ANY).optional("combine", IdKind.COMBINE).side(Side.SERVER)
			.output(a -> a.table("table").type())
			.build(Tables::lookup));
	}

	private static Node lookup(Args a) {
		Table table = a.table("table");
		ValueNode<?> of = a.value("of");
		ValueType given = a.type("of");
		String needs = switch (table.keys()) {
			case ENTITY -> ENTITY.accepts(given) ? null : "an entity or its id";
			case ITEM -> given == ITEM_STACK ? null : "an item or its id";
			case TEXT -> "text";
		};
		if (needs != null && given != STRING) throw a.error("of", "needs " + needs + " for " + table.id() + ", but this is " + given.words());
		DoubleBinaryOperator fold = a.has("combine") ? fold(a) : null;
		if (fold != null && table.type() != NUMBER) throw a.error("combine", table.id() + " isn't a number table, so it can only take first");
		boolean needed = a.expected() != ANY;
		Where where = a.where();
		return (ValueNode<Object>) c -> {
			Object value = find(table, of, fold, c, where);
			if (value == null && needed) throw new ScriptException("nothing in " + table.id() + " matches and it has no default", where);
			return value instanceof CompoundTag tag ? tag.copy() : value;
		};
	}

	@Nullable
	private static Object find(Table table, ValueNode<?> of, @Nullable DoubleBinaryOperator fold, Ctx c, Where where) {
		Object thing = of.eval(c);
		if (thing == null) throw new ScriptException("tried to look up nothing in " + table.id(), where);
		List<Object> matches = table.matches(thing);
		if (matches.isEmpty()) return table.fallback();
		if (fold == null) return matches.getLast();
		return matches.stream().mapToDouble(Double.class::cast).reduce(fold).orElseThrow();
	}

	@Nullable
	private static DoubleBinaryOperator fold(Args a) {
		return switch (a.literal("combine")) {
			case "first" -> null;
			case "sum" -> Double::sum;
			case "product" -> (x, y) -> x * y;
			case "max" -> Math::max;
			case "min" -> Math::min;
			case null, default -> throw a.error("combine", "expected one of " + String.join(", ", Table.COMBINE) + ", written right in the script");
		};
	}
}
