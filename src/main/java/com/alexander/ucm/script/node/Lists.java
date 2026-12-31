package com.alexander.ucm.script.node;

import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Args;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

import static com.alexander.ucm.script.ValueType.ANY;
import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.ENTITY_ID;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.STRING;

final class Lists {
	private static final int MAX_SIZE = 10_000;

	static void register(BiConsumer<String, NodeType> r) {
		r.accept("new_list", NodeType.value(ValueType.list(ANY)).id("holds", IdKind.VALUE_TYPE)
			.output(a -> ValueType.list(held(a)))
			.build(a -> {
				held(a);
				return (ValueNode<List<?>>) c -> List.of();
			}));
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
					return items.get(index(index.eval(c), items.size(), where));
				};
			}));
		r.accept("list_add", NodeType.value(ValueType.list(ANY)).in("list", ValueType.list(ANY)).in("value", ANY).optional("index", NUMBER)
			.output(a -> with(a, "value"))
			.build(Lists::add));
		r.accept("list_set", NodeType.value(ValueType.list(ANY)).in("list", ValueType.list(ANY)).in("index", NUMBER).in("value", ANY)
			.output(a -> with(a, "value"))
			.build(a -> {
				ValueNode<?> list = a.value("list"), value = a.value("value");
				NumberNode index = a.number("index");
				Where where = a.where();
				return (ValueNode<List<?>>) c -> {
					List<Object> items = new ArrayList<>((List<?>) list.eval(c));
					items.set(index(index.eval(c), items.size(), where), value.eval(c));
					return items;
				};
			}));
		r.accept("list_remove", NodeType.value(ValueType.list(ANY)).in("list", ValueType.list(ANY)).in("value", ANY)
			.output(a -> a.type("list"))
			.build(a -> {
				ValueNode<?> list = a.value("list"), value = item(a);
				return (ValueNode<List<?>>) c -> {
					List<Object> items = new ArrayList<>((List<?>) list.eval(c));
					int i = indexOf(items, value.eval(c));
					if (i >= 0) items.remove(i);
					return items;
				};
			}));
		r.accept("list_remove_at", NodeType.value(ValueType.list(ANY)).in("list", ValueType.list(ANY)).in("index", NUMBER)
			.output(a -> a.type("list"))
			.build(a -> {
				ValueNode<?> list = a.value("list");
				NumberNode index = a.number("index");
				Where where = a.where();
				return (ValueNode<List<?>>) c -> {
					List<Object> items = new ArrayList<>((List<?>) list.eval(c));
					items.remove(index(index.eval(c), items.size(), where));
					return items;
				};
			}));
		r.accept("list_contains", NodeType.value(BOOLEAN).in("list", ValueType.list(ANY)).in("value", ANY).build(a -> {
			ValueNode<?> list = a.value("list"), value = item(a);
			return (BoolNode) c -> indexOf((List<?>) list.eval(c), value.eval(c)) >= 0;
		}));
		r.accept("list_index_of", NodeType.value(NUMBER).in("list", ValueType.list(ANY)).in("value", ANY).build(a -> {
			ValueNode<?> list = a.value("list"), value = item(a);
			return (NumberNode) c -> indexOf((List<?>) list.eval(c), value.eval(c));
		}));
		r.accept("list_join", NodeType.value(ValueType.list(ANY)).in("a", ValueType.list(ANY)).in("b", ValueType.list(ANY))
			.output(a -> ValueType.common(a.type("a"), a.type("b")))
			.build(a -> {
				ValueNode<?> first = a.value("a"), second = a.value("b");
				Where where = a.where();
				return (ValueNode<List<?>>) c -> {
					List<Object> items = new ArrayList<>((List<?>) first.eval(c));
					items.addAll((List<?>) second.eval(c));
					checkSize("list", items.size(), where);
					return items;
				};
			}));
		r.accept("list_filter", NodeType.value(ValueType.list(ANY)).in("list", ValueType.list(ANY)).optionalName("element", "element")
			.in("condition", BOOLEAN).sees("condition")
			.output(a -> a.type("list"))
			.build(Lists::filter));
		r.accept("list_sort", NodeType.value(ValueType.list(ANY)).in("list", ValueType.list(ANY)).optionalName("element", "element")
			.in("by", NUMBER).sees("by").in("descending", BOOLEAN, false)
			.output(a -> a.type("list"))
			.build(Lists::sort));
	}

	static ValueType held(Args a) {
		ValueType type = a.valueType("holds");
		if (type == null || type == ANY || type.isList() || type.isMap()) throw a.error("holds", "unknown type '" + a.name("holds") + "'");
		return type;
	}

	// the list's type, widened so the new value fits too
	private static ValueType with(Args a, String value) {
		return ValueType.list(ValueType.common(a.type("list").element(), a.type(value)));
	}

	// the value to look for, a text and an entity id never equal each other
	private static ValueNode<?> item(Args a) {
		ValueType element = a.type("list").element();
		if (element == ENTITY_ID && a.type("value") != ANY) return a.value("value", ENTITY_ID);
		ValueNode<?> value = a.value("value");
		if (element != STRING || a.type("value") != ENTITY_ID) return value;
		return c -> value.eval(c) instanceof UUID id ? id.toString() : null;
	}

	// List.of() throws on indexOf(null)
	private static int indexOf(List<?> items, Object value) {
		for (int i = 0; i < items.size(); i++) {
			if (same(items.get(i), value)) return i;
		}
		return -1;
	}

	private static boolean same(Object a, Object b) {
		if (a instanceof ItemStack x && b instanceof ItemStack y) return ItemStack.isSameItemSameComponents(x, y);
		return Objects.equals(a, b);
	}

	static void checkSize(String what, int size, Where where) {
		if (size > MAX_SIZE) throw new ScriptException("the " + what + " would have " + size + " entries, the limit is " + MAX_SIZE, where);
	}

	private static int index(double value, int size, Where where) {
		int i = (int) value;
		if (i < 0 || i >= size) throw new ScriptException("index " + i + " is out of range, the list size is " + size, where);
		return i;
	}

	private static ValueNode<List<?>> add(Args a) {
		ValueNode<?> list = a.value("list"), value = a.value("value");
		NumberNode index = a.has("index") ? a.number("index") : null;
		Where where = a.where();
		return c -> {
			List<Object> items = new ArrayList<>((List<?>) list.eval(c));
			// one past the end is fine, that adds to the end
			double at = index == null ? items.size() : index.eval(c);
			int i = (int) at == items.size() ? items.size() : index(at, items.size(), where);
			items.add(i, value.eval(c));
			checkSize("list", items.size(), where);
			return items;
		};
	}

	private static ValueNode<List<?>> filter(Args a) {
		ValueNode<?> list = a.value("list");
		ValueType element = a.type("list").element();
		Where where = a.where();
		a.push();
		int slot = a.declare("element", element);
		BoolNode condition = a.bool("condition");
		a.pop();
		return c -> {
			List<Object> kept = new ArrayList<>();
			for (Object item : (List<?>) list.eval(c)) {
				c.step(where);
				c.set(slot, element, item);
				if (condition.eval(c)) kept.add(item);
			}
			return kept;
		};
	}

	private static ValueNode<List<?>> sort(Args a) {
		ValueNode<?> list = a.value("list");
		ValueType element = a.type("list").element();
		BoolNode descending = a.bool("descending");
		Where where = a.where();
		a.push();
		int slot = a.declare("element", element);
		NumberNode by = a.number("by");
		a.pop();
		return c -> {
			List<?> items = (List<?>) list.eval(c);
			// negated instead of a reversed order, NaN stays last that way
			double sign = descending.eval(c) ? -1 : 1;
			double[] keys = new double[items.size()];
			Integer[] order = new Integer[keys.length];
			for (int i = 0; i < keys.length; i++) {
				c.step(where);
				c.set(slot, element, items.get(i));
				keys[i] = sign * by.eval(c);
				order[i] = i;
			}
			Arrays.sort(order, Comparator.comparingDouble(i -> keys[i]));
			return Arrays.stream(order).map(items::get).collect(Collectors.toList());
		};
	}
}
