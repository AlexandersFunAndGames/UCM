package com.alexander.ucm.store;

import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.ENTITY;
import static com.alexander.ucm.script.ValueType.NBT;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.STRING;
import static com.alexander.ucm.script.ValueType.TEXT;
import static com.alexander.ucm.script.ValueType.VEC3;

public record DataKey(ResourceLocation id, ValueType type, Codec<Object> codec, Object fallback, boolean save, Sync sync, boolean keepOnDeath) {
	public static final List<String> TYPES = List.of("boolean", "number", "string", "vec3", "nbt", "text",
		"list<boolean>", "list<number>", "list<string>", "list<vec3>", "list<nbt>", "list<text>",
		"map<boolean>", "map<number>", "map<string>", "map<vec3>", "map<nbt>", "map<text>");
	private static final Set<String> KEYS = Set.of("type", "default", "save", "sync", "keep_on_death");
	private static Map<ResourceLocation, DataKey> active = Map.of();
	private static int generation;

	public static void use(Map<ResourceLocation, DataKey> keys) {
		active = keys;
		generation++;
	}

	public static int generation() {
		return generation;
	}

	@Nullable
	public static DataKey active(ResourceLocation id) {
		return active.get(id);
	}

	@Nullable
	public static DataKey parse(ResourceLocation file, ResourceLocation id, JsonElement json, List<LoadError> errors) {
		Parser parser = new Parser(file, errors);
		if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");
		for (String key : object.keySet()) {
			if (!KEYS.contains(key)) parser.fail(key, "unknown key '" + key + "'");
		}

		ValueType type = object.has("type") ? type(object.get("type"), parser) : parser.fail("type", "missing \"type\"");
		if (type == null) return null;

		Object fallback = fallback(type);
		if (object.has("default")) {
			fallback = read(type, object.get("default"));
			if (fallback == null) parser.fail("default", "expected a " + type + " value");
		}

		Sync sync = Sync.NONE;
		if (object.get("sync") instanceof JsonPrimitive p && p.isString() && Set.of("none", "self", "all").contains(p.getAsString())) {
			sync = Sync.valueOf(p.getAsString().toUpperCase(Locale.ROOT));
		} else if (object.has("sync")) {
			parser.fail("sync", "expected \"none\", \"self\" or \"all\"");
		}

		boolean save = flag(object, "save", true, parser);
		boolean keepOnDeath = flag(object, "keep_on_death", false, parser);
		return parser.failed() ? null : new DataKey(id, type, codec(type), fallback, save, sync, keepOnDeath);
	}

	@Nullable
	static ValueType type(JsonElement json, Parser parser) {
		ValueType type = json instanceof JsonPrimitive p && p.isString() ? ValueType.parse(p.getAsString()) : null;
		if (type == null) return parser.fail("type", "unknown type " + json);
		if (codec(type) != null) return type;
		ValueType base = type;
		while (base.isList() || base.isMap()) base = base.element();
		return parser.fail("type", ENTITY.accepts(base)
			? "entities can't be stored, the entity could be gone by the time it's read"
			: "can't store " + type + ", use boolean, number, string, vec3, nbt, text or a list or map of those");
	}

	@Nullable
	static Object read(ValueType type, JsonElement value) {
		// a list of pairs is only how maps are saved
		if (type.isMap() && !value.isJsonObject()) return null;
		return codec(type).parse(JsonOps.INSTANCE, value).result().orElse(null);
	}

	static boolean stores(String name) {
		ValueType type = ValueType.parse(name);
		return type != null && codec(type) != null;
	}

	public static boolean accepts(ValueType type, JsonElement value) {
		return codec(type) != null && read(type, value) != null;
	}

	@Override
	public Object fallback() {
		return fallback instanceof CompoundTag tag ? tag.copy() : fallback;
	}

	private static boolean flag(JsonObject object, String name, boolean fallback, Parser parser) {
		if (object.get(name) instanceof JsonPrimitive p && p.isBoolean()) return p.getAsBoolean();
		if (object.has(name)) parser.fail(name, "expected true or false");
		return fallback;
	}

	private static Object fallback(ValueType type) {
		if (type.isList()) return List.of();
		if (type.isMap()) return Map.of();
		if (type == BOOLEAN) return false;
		if (type == NUMBER) return 0.0;
		if (type == STRING) return "";
		if (type == VEC3) return Vec3.ZERO;
		if (type == NBT) return new CompoundTag();
		return Component.empty();
	}

	@Nullable
	private static Codec<Object> codec(ValueType type) {
		if (type.isList()) {
			Codec<Object> element = codec(type.element());
			return element == null ? null : element.listOf().xmap(list -> list, value -> new ArrayList<Object>((List<?>) value));
		}
		if (type.isMap()) {
			Codec<Object> element = codec(type.element());
			return element == null ? null : map(element);
		}
		if (type == BOOLEAN) return erase(Codec.BOOL, Boolean.class);
		if (type == NUMBER) return erase(Codec.DOUBLE, Double.class);
		if (type == STRING) return erase(Codec.STRING, String.class);
		if (type == VEC3) return erase(Vec3.CODEC, Vec3.class);
		if (type == NBT) return erase(CompoundTag.CODEC, CompoundTag.class);
		if (type == TEXT) return erase(ComponentSerialization.CODEC, Component.class);
		return null;
	}

	// saved as pairs, nbt compounds don't keep their order
	private static Codec<Object> map(Codec<Object> element) {
		Codec<List<Pair<String, Object>>> pairs = Codec.mapPair(ExtraCodecs.NON_EMPTY_STRING.fieldOf("key"), element.fieldOf("value")).codec().listOf();
		return Codec.either(pairs, Codec.unboundedMap(ExtraCodecs.NON_EMPTY_STRING, element)).xmap(either -> {
			Map<String, Object> map = new LinkedHashMap<>();
			either.ifLeft(list -> list.forEach(pair -> map.put(pair.getFirst(), pair.getSecond()))).ifRight(map::putAll);
			return map;
		}, value -> Either.left(((Map<?, ?>) value).entrySet().stream()
			.map(entry -> Pair.of((String) entry.getKey(), (Object) entry.getValue()))
			.toList()));
	}

	private static <T> Codec<Object> erase(Codec<T> codec, Class<T> type) {
		return codec.xmap(value -> value, type::cast);
	}

	public enum Sync {
		NONE,
		SELF,
		ALL
	}
}
