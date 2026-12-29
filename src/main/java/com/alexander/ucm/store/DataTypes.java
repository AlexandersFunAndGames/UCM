package com.alexander.ucm.store;

import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

public final class DataTypes {
	public static final String TYPES = "types/";

	private final Map<ResourceLocation, JsonElement> files = new TreeMap<>();
	private final Map<ResourceLocation, ValueType> types = new HashMap<>();
	private final Set<ResourceLocation> failed = new HashSet<>();
	private final List<ResourceLocation> chain = new ArrayList<>();
	private final List<LoadError> errors;

	private DataTypes(List<LoadError> errors) {
		this.errors = errors;
	}

	public static Map<ResourceLocation, ValueType> load(Map<ResourceLocation, JsonElement> files, List<LoadError> errors) {
		DataTypes loader = new DataTypes(errors);
		files.forEach((file, json) -> {
			if (file.getPath().startsWith(TYPES)) loader.files.put(file.withPath(file.getPath().substring(TYPES.length())), json);
		});
		loader.files.keySet().forEach(loader::load);
		return loader.types;
	}

	private void load(ResourceLocation id) {
		if (types.containsKey(id) || failed.contains(id)) return;
		chain.add(id);
		Map<String, ValueType.Field> fields = fields(files.get(id), new Parser(id.withPrefix(TYPES), errors));
		chain.removeLast();
		if (fields == null) failed.add(id);
		else types.put(id, ValueType.object(id, fields));
	}

	@Nullable
	private Map<String, ValueType.Field> fields(JsonElement json, Parser parser) {
		if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");
		for (String key : object.keySet()) {
			if (!key.equals("fields")) parser.fail(key, "unknown key '" + key + "'");
		}
		if (!object.has("fields")) return parser.fail("fields", "missing \"fields\"");
		if (!(object.get("fields") instanceof JsonObject declared)) {
			return parser.fail("fields", "expected an object like {\"combo\": {\"type\": \"number\", \"default\": 0}}");
		}
		Map<String, ValueType.Field> fields = new LinkedHashMap<>();
		declared.entrySet().forEach(entry -> {
			ValueType.Field field = field(entry.getKey(), entry.getValue(), parser);
			if (field != null) fields.put(entry.getKey(), field);
		});
		return parser.failed() ? null : fields;
	}

	@Nullable
	private ValueType.Field field(String name, JsonElement json, Parser parser) {
		String at = "fields." + name;
		if (!Parser.isName(name)) return parser.fail(at, "expected a name like \"my_field\"");
		if (!(json instanceof JsonObject object)) return parser.fail(at, "expected an object like {\"type\": \"number\", \"default\": 0}");
		for (String key : object.keySet()) {
			if (!key.equals("type") && !key.equals("default")) parser.fail(at + "." + key, "unknown key '" + key + "'");
		}
		if (!object.has("type")) return parser.fail(at + ".type", "missing \"type\"");
		if (object.get("type") instanceof JsonPrimitive p && !loadInside(p.getAsString(), at + ".type", parser)) return null;
		ValueType type = DataKey.type(object.get("type"), at + ".type", types, parser);
		if (type == null) return null;
		Object fallback = object.has("default") ? DataKey.read(type, object.get("default")) : DataKey.fallback(type);
		return fallback == null ? parser.fail(at + ".default", "expected a " + type + " value") : new ValueType.Field(type, fallback);
	}

	private boolean loadInside(String name, String at, Parser parser) {
		ResourceLocation id = ValueType.id(ValueType.base(name), parser.namespace());
		if (id == null || !files.containsKey(id)) return true;
		if (chain.contains(id)) {
			String loop = chain.subList(chain.indexOf(id), chain.size()).stream().map(type -> type + " > ").collect(Collectors.joining());
			parser.fail(at, "a type can't contain itself: " + loop + id);
			return false;
		}
		load(id);
		if (failed.contains(id)) parser.fail(at, id + " failed to load");
		return !failed.contains(id);
	}
}
