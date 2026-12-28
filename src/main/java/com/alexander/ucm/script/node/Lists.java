package com.alexander.ucm.script.node;

import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;

import java.util.List;
import java.util.function.BiConsumer;

import static com.alexander.ucm.script.ValueType.ANY;
import static com.alexander.ucm.script.ValueType.NUMBER;

final class Lists {
	static void register(BiConsumer<String, NodeType> r) {
		r.accept("list_size", NodeType.value(NUMBER).in("list", ValueType.list(ANY)).build(a -> {
			ValueNode<?> list = a.value("list");
			return (NumberNode) c -> ((List<?>) list.eval(c)).size();
		}));
		r.accept("list_get", NodeType.value(ANY).in("list", ValueType.list(ANY)).in("index", NUMBER)
			.output(a -> a.type("list").element())
			.build(a -> {
				ValueNode<?> list = a.value("list");
				NumberNode index = a.number("index");
				Where where = a.where();
				return (ValueNode<Object>) c -> {
					List<?> items = (List<?>) list.eval(c);
					int i = (int) index.eval(c);
					if (i < 0 || i >= items.size()) throw new ScriptException("index " + i + " is out of range, the list size is " + items.size(), where);
					return items.get(i);
				};
			}));
	}
}
