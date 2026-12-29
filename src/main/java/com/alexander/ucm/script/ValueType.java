package com.alexander.ucm.script;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ValueType {
	private static final Map<String, ValueType> BY_NAME = new LinkedHashMap<>();

	public static final ValueType ANY = named("any", "a value", null);
	public static final ValueType BOOLEAN = named("boolean", "true or false", null);
	public static final ValueType NUMBER = named("number", "a number", null);
	public static final ValueType STRING = named("string", "text", null);
	public static final ValueType TEXT = named("text", "formatted text", null);
	public static final ValueType VEC3 = named("vec3", "a vector", null);
	public static final ValueType ENTITY = named("entity", "an entity", null);
	public static final ValueType LIVING = named("living", "a living entity", ENTITY);
	public static final ValueType MOB = named("mob", "a mob", LIVING);
	public static final ValueType PLAYER = named("player", "a player", LIVING);
	public static final ValueType ITEM_STACK = named("item_stack", "an item", null);
	public static final ValueType NBT = named("nbt", "NBT", null);
	public static final ValueType LEVEL = named("level", "a level", null);
	public static final ValueType BLOCK_STATE = named("block_state", "a block state", null);
	public static final ValueType CHUNK = named("chunk", "a chunk", null);
	public static final ValueType WORLD = named("world", "the whole world", null);

	private final String name;
	private final String words;
	@Nullable
	private final ValueType parent;
	@Nullable
	private final ValueType element;

	private ValueType(String name, String words, @Nullable ValueType parent, @Nullable ValueType element) {
		this.name = name;
		this.words = words;
		this.parent = parent;
		this.element = element;
	}

	private static ValueType named(String name, String words, @Nullable ValueType parent) {
		ValueType type = new ValueType(name, words, parent, null);
		BY_NAME.put(name, type);
		return type;
	}

	public static ValueType list(ValueType element) {
		return new ValueType("list<" + element.name + ">", "a list<" + element.name + ">", null, element);
	}

	public static ValueType map(ValueType element) {
		return new ValueType("map<" + element.name + ">", "a map<" + element.name + ">", null, element);
	}

	@Nullable
	public static ValueType parse(String name) {
		if (name.startsWith("list<") && name.endsWith(">")) {
			ValueType element = parse(name.substring(5, name.length() - 1));
			return element == null ? null : list(element);
		}
		if (name.startsWith("map<") && name.endsWith(">")) {
			ValueType element = parse(name.substring(4, name.length() - 1));
			return element == null ? null : map(element);
		}
		return BY_NAME.get(name);
	}

	public static List<String> names() {
		List<String> names = new ArrayList<>(BY_NAME.keySet());
		BY_NAME.keySet().forEach(name -> names.add("list<" + name + ">"));
		BY_NAME.keySet().forEach(name -> names.add("map<" + name + ">"));
		return names;
	}

	public String words() {
		return words;
	}

	public boolean isList() {
		return name.startsWith("list<");
	}

	public boolean isMap() {
		return name.startsWith("map<");
	}

	public ValueType element() {
		return element == null ? ANY : element;
	}

	public boolean accepts(ValueType other) {
		if (this == ANY || equals(other)) return true;
		if (element != null) return isList() == other.isList() && other.element != null && element.accepts(other.element);
		for (ValueType t = other.parent; t != null; t = t.parent) {
			if (t == this) return true;
		}
		return false;
	}

	public static ValueType common(ValueType a, ValueType b) {
		if (a.accepts(b)) return a;
		if (b.accepts(a)) return b;
		if (a.isList() && b.isList()) return list(common(a.element, b.element));
		if (a.isMap() && b.isMap()) return map(common(a.element, b.element));
		for (ValueType t = a.parent; t != null; t = t.parent) {
			if (t.accepts(b)) return t;
		}
		return ANY;
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof ValueType other && name.equals(other.name);
	}

	@Override
	public int hashCode() {
		return name.hashCode();
	}

	@Override
	public String toString() {
		return name;
	}
}
