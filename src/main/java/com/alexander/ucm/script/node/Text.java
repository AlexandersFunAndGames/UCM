package com.alexander.ucm.script.node;

import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.ValueType;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.BiConsumer;

import static com.alexander.ucm.script.ValueType.ANY;
import static com.alexander.ucm.script.ValueType.STRING;

public final class Text {
	static void register(BiConsumer<String, NodeType> r) {
		r.accept("concat", NodeType.value(STRING).in("parts", ValueType.list(ANY)).build(a -> {
			ValueNode<?> parts = a.value("parts");
			return (ValueNode<String>) c -> {
				StringBuilder out = new StringBuilder();
				for (Object part : (List<?>) parts.eval(c)) {
					out.append(format(part));
				}
				return out.toString();
			};
		}));
		r.accept("to_string", NodeType.value(STRING).in("value", ANY).build(a -> {
			ValueNode<?> value = a.value("value");
			return (ValueNode<String>) c -> format(value.eval(c));
		}));
	}

	public static String format(Object value) {
		if (value instanceof Double d && d == Math.rint(d) && !Double.isInfinite(d)) return Long.toString(d.longValue());
		if (value instanceof Component component) return component.getString();
		return String.valueOf(value);
	}
}
