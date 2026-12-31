package com.alexander.ucm.script;

import com.alexander.ucm.script.compile.Parser;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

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
	// a java UUID, the zero one is nobody
	public static final ValueType ENTITY_ID = named("uuid", "an entity id", null);
	public static final ValueType LEVEL = named("level", "a level", null);
	public static final ValueType BLOCK_STATE = named("block_state", "a block state", null);
	public static final ValueType CHUNK = named("chunk", "a chunk", null);
	public static final ValueType WORLD = named("world", "the whole world", null);
	// every data type fits it, files can't name it
	public static final ValueType OBJECT = new ValueType("object", "a value of some data type", null, null, Map.of());

	private final String name;
	private final String words;
	@Nullable
	private final ValueType parent;
	@Nullable
	private final ValueType element;
	private final Map<String, Field> fields;

	private ValueType(String name, String words, @Nullable ValueType parent, @Nullable ValueType element, Map<String, Field> fields) {
		this.name = name;
		this.words = words;
		this.parent = parent;
		this.element = element;
		this.fields = fields;
	}

	private static ValueType named(String name, String words, @Nullable ValueType parent) {
		ValueType type = new ValueType(name, words, parent, null, Map.of());
		BY_NAME.put(name, type);
		return type;
	}

	public static ValueType list(ValueType element) {
		return new ValueType("list<" + element.name + ">", "a list<" + element.name + ">", null, element, Map.of());
	}

	public static ValueType map(ValueType element) {
		return new ValueType("map<" + element.name + ">", "a map<" + element.name + ">", null, element, Map.of());
	}

	public static ValueType object(ResourceLocation id, Map<String, Field> fields) {
		return new ValueType(id.toString(), "a " + id, OBJECT, null, Collections.unmodifiableMap(fields));
	}

	@Nullable
	public static ValueType parse(String name) {
		return parse(name, "", Map.of());
	}

	@Nullable
	public static ValueType parse(String name, String namespace, Map<ResourceLocation, ValueType> types) {
		if (name.startsWith("list<") && name.endsWith(">")) {
			ValueType element = parse(name.substring(5, name.length() - 1), namespace, types);
			return element == null ? null : list(element);
		}
		if (name.startsWith("map<") && name.endsWith(">")) {
			ValueType element = parse(name.substring(4, name.length() - 1), namespace, types);
			return element == null ? null : map(element);
		}
		ResourceLocation id = id(name, namespace);
		return id == null ? BY_NAME.get(name) : types.get(id);
	}

	// null for the built in ones
	@Nullable
	public static ResourceLocation id(String name, String namespace) {
		if (BY_NAME.containsKey(name)) return null;
		return Parser.id(name, namespace);
	}

	// what a list or map holds, however deep
	public static String base(String name) {
		while (name.endsWith(">") && (name.startsWith("list<") || name.startsWith("map<"))) name = name.substring(name.indexOf('<') + 1, name.length() - 1);
		return name;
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

	public boolean isObject() {
		return parent == OBJECT;
	}

	public ValueType element() {
		return element == null ? ANY : element;
	}

	public Map<String, Field> fields() {
		return fields;
	}

	@Nullable
	public ValueType inside(String key) {
		if (!isObject()) return element();
		Field field = fields.get(key);
		return field == null ? null : field.type;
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
		return o instanceof ValueType other && name.equals(other.name) && Objects.equals(element, other.element) && fields.equals(other.fields);
	}

	@Override
	public int hashCode() {
		return name.hashCode();
	}

	@Override
	public String toString() {
		return name;
	}

	public record Field(ValueType type, Object fallback) {
	}
}
