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
import com.alexander.ucm.store.DataKey;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

import static com.alexander.ucm.script.ValueType.ANY;
import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.STRING;

final class Maps {
	static void register(BiConsumer<String, NodeType> r) {
		r.accept("new_map", NodeType.value(ValueType.map(ANY)).id("holds", IdKind.VALUE_TYPE)
			.output(a -> ValueType.map(Lists.held(a)))
			.build(a -> {
				Lists.held(a);
				return (ValueNode<Map<?, ?>>) c -> Map.of();
			}));
		r.accept("map_get", NodeType.value(ANY).in("map", ValueType.map(ANY)).in("key", ANY).optional("default", ANY)
			.output(a -> a.type("map").element())
			.build(Maps::get));
		r.accept("map_set", NodeType.value(ValueType.map(ANY)).in("map", ValueType.map(ANY)).in("key", ANY).in("value", ANY)
			.output(a -> ValueType.map(ValueType.common(a.type("map").element(), a.type("value"))))
			.build(Maps::set));
		r.accept("map_remove", NodeType.value(ValueType.map(ANY)).in("map", ValueType.map(ANY)).in("key", ANY)
			.output(a -> a.type("map"))
			.build(a -> {
				ValueNode<?> map = a.value("map");
				ValueNode<String> key = key(a);
				return (ValueNode<Map<?, ?>>) c -> {
					Map<Object, Object> entries = new LinkedHashMap<>((Map<?, ?>) map.eval(c));
					entries.remove(key.eval(c));
					return entries;
				};
			}));
		r.accept("map_has", NodeType.value(BOOLEAN).in("map", ValueType.map(ANY)).in("key", ANY).build(a -> {
			ValueNode<?> map = a.value("map");
			ValueNode<String> key = key(a);
			return (BoolNode) c -> ((Map<?, ?>) map.eval(c)).containsKey(key.eval(c));
		}));
		r.accept("map_size", NodeType.value(NUMBER).in("map", ValueType.map(ANY)).build(a -> {
			ValueNode<?> map = a.value("map");
			return (NumberNode) c -> ((Map<?, ?>) map.eval(c)).size();
		}));
		r.accept("map_keys", NodeType.value(ValueType.list(STRING)).in("map", ValueType.map(ANY)).build(a -> {
			ValueNode<?> map = a.value("map");
			return (ValueNode<List<?>>) c -> new ArrayList<>(((Map<?, ?>) map.eval(c)).keySet());
		}));
		r.accept("map_values", NodeType.value(ValueType.list(ANY)).in("map", ValueType.map(ANY))
			.output(a -> ValueType.list(a.type("map").element()))
			.build(a -> {
				ValueNode<?> map = a.value("map");
				return (ValueNode<List<?>>) c -> new ArrayList<>(((Map<?, ?>) map.eval(c)).values());
			}));
	}

	// an entity counts as its uuid
	private static ValueNode<String> key(Args a) {
		ValueType type = a.type("key");
		if (type != ANY && type != STRING && type != ValueType.ENTITY_ID && !ValueType.ENTITY.accepts(type))
			throw a.error("key", "a key is text, an entity or an entity id, not " + type.words() + ". Put it in To Text first");
		ValueNode<?> key = a.value("key");
		Where where = a.where("key");
		return c -> {
			Object k = key.eval(c);
			if (k instanceof Entity entity) return entity.getStringUUID();
			if (k instanceof UUID id && !id.equals(DataKey.NOBODY)) return id.toString();
			if (k instanceof UUID) throw new ScriptException("the key is empty", where);
			if (k == null || "".equals(k)) throw new ScriptException("the key is empty", where);
			if (k instanceof String text) return text;
			throw new ScriptException("a key is text or an entity, put it in To Text first", where);
		};
	}

	private static ValueNode<Object> get(Args a) {
		ValueNode<?> map = a.value("map");
		ValueNode<String> key = key(a);
		ValueType element = a.type("map").element();
		ValueNode<?> fallback = a.has("default") ? a.nullable("default", element) : null;
		boolean neverEmpty = element == NUMBER || element == BOOLEAN;
		Where where = a.where();
		return c -> {
			String k = key.eval(c);
			Object value = ((Map<?, ?>) map.eval(c)).get(k);
			if (value != null) return value;
			if (fallback != null) return fallback.eval(c);
			if (neverEmpty) throw new ScriptException("the map has no key \"" + k + "\", give a default for that", where);
			return null;
		};
	}

	private static ValueNode<Map<?, ?>> set(Args a) {
		ValueNode<?> map = a.value("map");
		ValueNode<String> key = key(a);
		ValueNode<?> value = a.value("value");
		Where where = a.where();
		return c -> {
			Map<Object, Object> entries = new LinkedHashMap<>((Map<?, ?>) map.eval(c));
			String k = key.eval(c);
			Object v = value.eval(c);
			if (v == null) throw new ScriptException("there's no value to put in the map", where);
			entries.put(k, v);
			Lists.checkSize("map", entries.size(), where);
			return entries;
		};
	}
}
