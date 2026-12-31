package com.alexander.ucm.store;

import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.RecordBuilder;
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
import java.util.UUID;

import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.ENTITY;
import static com.alexander.ucm.script.ValueType.ENTITY_ID;
import static com.alexander.ucm.script.ValueType.NBT;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.STRING;
import static com.alexander.ucm.script.ValueType.TEXT;
import static com.alexander.ucm.script.ValueType.VEC3;

public record DataKey(ResourceLocation id, ValueType type, Codec<Object> codec, Object fallback, boolean save, Sync sync, boolean keepOnDeath) {
	public static final List<String> TYPES = List.of("boolean", "number", "string", "vec3", "nbt", "text", "uuid",
		"list<boolean>", "list<number>", "list<string>", "list<vec3>", "list<nbt>", "list<text>", "list<uuid>",
		"map<boolean>", "map<number>", "map<string>", "map<vec3>", "map<nbt>", "map<text>", "map<uuid>");
	public static final UUID NOBODY = new UUID(0, 0);
	// saved as text so data files can write one, nobody is empty text
	private static final Codec<UUID> ID_CODEC = Codec.STRING.comapFlatMap(
		text -> entityId(text) == null ? DataResult.error(() -> "not an entity id: " + text) : DataResult.success(entityId(text)),
		id -> id.equals(NOBODY) ? "" : id.toString());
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
	public static DataKey parse(ResourceLocation file, ResourceLocation id, JsonElement json, Map<ResourceLocation, ValueType> types,
		List<LoadError> errors) {
		Parser parser = new Parser(file, errors);
		if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");
		for (String key : object.keySet()) {
			if (!KEYS.contains(key)) parser.fail(key, "unknown key '" + key + "'");
		}

		ValueType type = object.has("type") ? type(object.get("type"), "type", types, parser) : parser.fail("type", "missing \"type\"");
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
	static ValueType type(JsonElement json, String at, Map<ResourceLocation, ValueType> types, Parser parser) {
		ValueType type = json instanceof JsonPrimitive p && p.isString() ? ValueType.parse(p.getAsString(), parser.namespace(), types) : null;
		if (type == null) return parser.fail(at, "unknown type " + json);
		if (stores(type)) return type;
		ValueType base = type;
		while (base.isList() || base.isMap()) base = base.element();
		return parser.fail(at, ENTITY.accepts(base)
			? "entities can't be stored, the entity could be gone by the time it's read"
			: "can't store " + type + ", use boolean, number, string, vec3, nbt, text, uuid, a data type or a list or map of those");
	}

	@Nullable
	static Object read(ValueType type, JsonElement json) {
		if (type.isList()) {
			if (!(json instanceof JsonArray array)) return null;
			List<Object> list = new ArrayList<>(array.size());
			for (JsonElement item : array) {
				Object value = read(type.element(), item);
				if (value == null) return null;
				list.add(value);
			}
			return list;
		}
		if (type.isMap() || type.isObject()) {
			if (!(json instanceof JsonObject object)) return null;
			Map<String, Object> entries = defaults(type);
			for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
				ValueType inside = type.inside(entry.getKey());
				Object value = inside == null || entry.getKey().isEmpty() ? null : read(inside, entry.getValue());
				if (value == null) return null;
				entries.put(entry.getKey(), value);
			}
			return entries;
		}
		return codec(type).parse(JsonOps.INSTANCE, json).result().orElse(null);
	}

	@Nullable
	public static UUID entityId(String text) {
		if (text.isEmpty()) return NOBODY;
		// fromString also takes short forms like 1-2-3-4-5
		if (text.length() != 36) return null;
		try {
			return UUID.fromString(text);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	public static boolean stores(ValueType type) {
		return codec(type) != null;
	}

	public static boolean accepts(ValueType type, JsonElement value) {
		return stores(type) && read(type, value) != null;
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

	// empty for a map
	public static Map<String, Object> defaults(ValueType type) {
		Map<String, Object> values = new LinkedHashMap<>();
		type.fields().forEach((name, field) -> values.put(name, field.fallback()));
		return values;
	}

	static Object fallback(ValueType type) {
		if (type.isList()) return List.of();
		if (type.isObject()) return defaults(type);
		if (type.isMap()) return Map.of();
		if (type == BOOLEAN) return false;
		if (type == NUMBER) return 0.0;
		if (type == STRING) return "";
		if (type == VEC3) return Vec3.ZERO;
		if (type == NBT) return new CompoundTag();
		if (type == ENTITY_ID) return NOBODY;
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
		if (type.isObject()) return new ObjectCodec(type);
		if (type == BOOLEAN) return erase(Codec.BOOL, Boolean.class);
		if (type == NUMBER) return erase(Codec.DOUBLE, Double.class);
		if (type == STRING) return erase(Codec.STRING, String.class);
		if (type == VEC3) return erase(Vec3.CODEC, Vec3.class);
		if (type == NBT) return erase(CompoundTag.CODEC, CompoundTag.class);
		if (type == ENTITY_ID) return erase(ID_CODEC, UUID.class);
		if (type == TEXT) return erase(ComponentSerialization.CODEC, Component.class);
		return null;
	}

	// saved as pairs, nbt compounds don't keep their order
	private static Codec<Object> map(Codec<Object> element) {
		return Codec.mapPair(ExtraCodecs.NON_EMPTY_STRING.fieldOf("key"), element.fieldOf("value")).codec().listOf().xmap(pairs -> {
			Map<String, Object> map = new LinkedHashMap<>();
			pairs.forEach(pair -> map.put(pair.getFirst(), pair.getSecond()));
			return map;
		}, value -> ((Map<?, ?>) value).entrySet().stream()
			.map(entry -> Pair.of((String) entry.getKey(), (Object) entry.getValue()))
			.toList());
	}

	private static <T> Codec<Object> erase(Codec<T> codec, Class<T> type) {
		return codec.xmap(value -> value, type::cast);
	}

	// fields are saved with their type, the file can change before they're read again
	private record ObjectCodec(ValueType type, Map<String, Codec<Object>> fields) implements Codec<Object> {
		ObjectCodec(ValueType type) {
			this(type, new LinkedHashMap<>());
			type.fields().forEach((name, field) -> fields.put(name, codec(field.type())));
		}

		@Override
		public <T> DataResult<T> encode(Object value, DynamicOps<T> ops, T prefix) {
			RecordBuilder<T> saved = ops.mapBuilder();
			fields.forEach((name, codec) -> saved.add(name, ops.mapBuilder()
				.add("type", ops.createString(type.inside(name).toString()))
				.add("value", codec.encodeStart(ops, ((Map<?, ?>) value).get(name)))
				.build(ops.empty())));
			return saved.build(prefix);
		}

		@Override
		public <T> DataResult<Pair<Object, T>> decode(DynamicOps<T> ops, T input) {
			return ops.getMap(input).map(saved -> {
				Map<String, Object> values = defaults(type);
				fields.forEach((name, codec) -> ops.getMap(saved.get(name)).result()
					.filter(field -> ops.getStringValue(field.get("type")).result().filter(type.inside(name).toString()::equals).isPresent())
					.flatMap(field -> codec.parse(ops, field.get("value")).result())
					.ifPresent(field -> values.put(name, field)));
				return Pair.of(values, ops.empty());
			});
		}
	}

	public enum Sync {
		NONE,
		SELF,
		ALL
	}
}
