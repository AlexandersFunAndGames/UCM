package com.alexander.ucm.editor.model;

import com.alexander.ucm.script.NodeType.InputKind;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public sealed interface Slot permits Block, Slot.Literal, Slot.Var, Slot.ListOf, Slot.MapOf, Slot.Raw {
	JsonElement encode();

	static Slot decode(JsonElement json, InputKind kind) {
		boolean plain = kind == InputKind.NAME || kind == InputKind.ID;
		if (json instanceof JsonObject object) {
			if (kind == InputKind.ARGS && !object.has("type")) {
				Map<String, Slot> entries = new LinkedHashMap<>();
				object.entrySet().forEach(entry -> entries.put(entry.getKey(), decode(entry.getValue(), InputKind.VALUE)));
				return new MapOf(entries);
			}
			Block block = Block.decode(object);
			return block == null ? new Raw(json) : block;
		}
		if (json instanceof JsonArray array && !plain && kind != InputKind.ARGS) {
			List<Slot> items = new ArrayList<>(array.size());
			array.forEach(item -> items.add(decode(item, InputKind.VALUE)));
			return new ListOf(items);
		}
		if (!(json instanceof JsonPrimitive p) || kind == InputKind.ARGS) return new Raw(json);
		if (!p.isString()) return plain ? new Raw(json) : new Literal(p);

		String text = p.getAsString();
		if (!text.startsWith("$")) return new Literal(p);
		if (plain) return new Raw(json);
		if (text.startsWith("$$")) return new Literal(new JsonPrimitive(text.substring(1)));
		return Parser.isName(text.substring(1)) ? new Var(text.substring(1)) : new Raw(json);
	}

	record Literal(JsonPrimitive value) implements Slot {
		@Override
		public JsonElement encode() {
			return value.isString() && value.getAsString().startsWith("$") ? new JsonPrimitive("$" + value.getAsString()) : value;
		}
	}

	record Var(String name) implements Slot {
		@Override
		public JsonElement encode() {
			return new JsonPrimitive("$" + name);
		}
	}

	record ListOf(List<Slot> items, @Nullable JsonElement one) implements Slot {
		public ListOf(List<Slot> items) {
			this(items, null);
		}

		@Override
		public JsonElement encode() {
			if (one != null && items.size() == 1 && items.getFirst().encode().equals(one)) return one;
			JsonArray array = new JsonArray();
			items.forEach(item -> array.add(item.encode()));
			return array;
		}
	}

	record MapOf(Map<String, Slot> entries) implements Slot {
		@Override
		public JsonElement encode() {
			JsonObject object = new JsonObject();
			entries.forEach((key, value) -> object.add(key, value.encode()));
			return object;
		}
	}

	record Raw(JsonElement json) implements Slot {
		@Override
		public JsonElement encode() {
			return json;
		}
	}
}
