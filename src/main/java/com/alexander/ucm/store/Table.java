package com.alexander.ucm.store;

import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public record Table(ResourceLocation id, Keys keys, ValueType type, @Nullable Object fallback,
	Map<Object, Object> ids, Map<TagKey<?>, Object> tags, List<String> packs) {
	public static final String TABLES = "tables/";
	public static final List<String> COMBINE = List.of("first", "sum", "product", "max", "min");
	private static final Set<String> FIELDS = Set.of("keys", "type", "default", "replace", "entries");

	public record Copy(String pack, @Nullable JsonElement json) {
	}

	// copies are ordered lowest pack first
	@Nullable
	public static Table merge(ResourceLocation file, List<Copy> copies, Map<ResourceLocation, ValueType> types, List<LoadError> errors) {
		Keys keys = null;
		ValueType type = null;
		for (Copy copy : copies) {
			if (!(copy.json() instanceof JsonObject object)) continue;
			if (keys == null) keys = Keys.parse(object.get("keys"));
			if (type == null && object.get("type") instanceof JsonPrimitive p && p.isString()) {
				ValueType declared = ValueType.parse(p.getAsString(), file.getNamespace(), types);
				if (declared != null && DataKey.stores(declared)) type = declared;
			}
		}

		Object fallback = null;
		LinkedHashMap<Object, Object> entries = new LinkedHashMap<>();
		List<String> loaded = new ArrayList<>();
		for (Copy copy : copies) {
			List<LoadError> found = new ArrayList<>();
			Parser parser = new Parser(file, found);
			Map<Object, Object> added = entries(copy.json(), keys, type, types, parser);
			for (LoadError error : found) {
				errors.add(copies.size() == 1 ? error : new LoadError(file, error.path(), error.message() + " (in " + copy.pack() + ")"));
			}
			if (parser.failed()) continue;
			loaded.add(copy.pack());
			JsonObject object = copy.json().getAsJsonObject();
			if (object.has("default")) fallback = DataKey.read(type, object.get("default"));
			if (object.has("replace") && object.get("replace").getAsBoolean()) entries.clear();
			added.forEach(entries::putLast);
		}
		if (loaded.isEmpty()) return null;

		Map<Object, Object> ids = new LinkedHashMap<>();
		Map<TagKey<?>, Object> tags = new LinkedHashMap<>();
		entries.forEach((key, value) -> {
			if (key instanceof TagKey<?> tag) tags.put(tag, value);
			else ids.put(key, value);
		});
		return new Table(file.withPath(file.getPath().substring(TABLES.length())), keys, type, fallback, ids, tags, loaded);
	}

	private static Map<Object, Object> entries(@Nullable JsonElement json, @Nullable Keys keys, @Nullable ValueType type,
		Map<ResourceLocation, ValueType> types, Parser parser) {
		Map<Object, Object> entries = new LinkedHashMap<>();
		if (!(json instanceof JsonObject object)) {
			parser.fail("", json == null ? "isn't valid JSON, the log says where" : "expected an object");
			return entries;
		}
		for (String field : object.keySet()) {
			if (!FIELDS.contains(field)) parser.fail(field, "unknown key '" + field + "'");
		}
		if (object.has("keys")) {
			Keys declared = Keys.parse(object.get("keys"));
			if (declared == null) parser.fail("keys", "expected \"entity\", \"item\" or \"text\"");
			else if (declared != keys) parser.fail("keys", "is " + declared + " here, but " + keys + " in another pack");
		} else if (keys == null) {
			parser.fail("keys", "missing \"keys\"");
		}
		if (object.has("type")) {
			ValueType declared = DataKey.type(object.get("type"), "type", types, parser);
			if (declared != null && !declared.equals(type)) parser.fail("type", "is " + declared + " here, but " + type + " in another pack");
		} else if (type == null) {
			parser.fail("type", "missing \"type\"");
		}
		if (object.has("replace") && !(object.get("replace") instanceof JsonPrimitive p && p.isBoolean())) parser.fail("replace", "expected true or false");
		if (object.has("entries") && !object.get("entries").isJsonObject()) {
			parser.fail("entries", "expected an object like {\"minecraft:zombie\": 0.5}");
		}
		if (parser.failed()) return entries;

		if (object.has("default") && DataKey.read(type, object.get("default")) == null) parser.fail("default", "expected a " + type + " value");
		if (!(object.get("entries") instanceof JsonObject list)) return entries;
		list.entrySet().forEach(entry -> {
			String at = "entries." + entry.getKey();
			Object key = keys.key(entry.getKey()), value = DataKey.read(type, entry.getValue());
			if (key == null) parser.fail(at, "expected an id or tag, like \"minecraft:zombie\" or \"#minecraft:undead\"");
			else if (value == null) parser.fail(at, "expected a " + type + " value");
			else entries.put(key, value);
		});
		return entries;
	}

	public List<Object> matches(Object of) {
		List<Object> found = new ArrayList<>();
		Object id = of;
		if (keys != Keys.TEXT) {
			Holder<?> holder = keys.holder(of);
			if (holder == null) return found;
			tags.forEach((tag, value) -> {
				if (is(holder, tag)) found.add(value);
			});
			id = holder.unwrapKey().orElseThrow().location();
		}
		Object own = ids.get(id);
		if (own != null) found.add(own);
		return found;
	}

	@SuppressWarnings("unchecked")
	private static <T> boolean is(Holder<T> holder, TagKey<?> tag) {
		return holder.is((TagKey<T>) tag);
	}

	public enum Keys {
		ENTITY,
		ITEM,
		TEXT;

		@Nullable
		private static Keys parse(@Nullable JsonElement json) {
			for (Keys keys : values()) {
				if (json instanceof JsonPrimitive p && p.getAsString().equals(keys.toString())) return keys;
			}
			return null;
		}

		@Nullable
		private Object key(String key) {
			if (this == TEXT) return key;
			boolean tag = key.startsWith("#");
			ResourceLocation id = ResourceLocation.tryParse(tag ? key.substring(1) : key);
			if (id == null || id.getPath().isEmpty()) return null;
			if (!tag) return id;
			return this == ENTITY ? TagKey.create(Registries.ENTITY_TYPE, id) : TagKey.create(Registries.ITEM, id);
		}

		@Nullable
		private Holder<?> holder(Object of) {
			if (of instanceof Entity entity) return entity.getType().builtInRegistryHolder();
			if (of instanceof ItemStack stack) return stack.getItemHolder();
			ResourceLocation id = ResourceLocation.tryParse((String) of);
			if (id == null) return null;
			return (this == ENTITY ? BuiltInRegistries.ENTITY_TYPE : BuiltInRegistries.ITEM).getHolder(id).orElse(null);
		}

		@Override
		public String toString() {
			return name().toLowerCase(Locale.ROOT);
		}
	}
}
