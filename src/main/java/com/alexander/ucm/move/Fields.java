package com.alexander.ucm.move;

import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.Set;

public final class Fields {
	@Nullable
	static Boolean state(JsonObject object, String key, String at, Parser parser) {
		return object.has(key) ? flag(object, key, false, at, parser) : null;
	}

	@Nullable
	public static ResourceLocation id(JsonElement json, String path, Parser parser) {
		ResourceLocation id = json instanceof JsonPrimitive p && p.isString() ? Parser.id(p.getAsString()) : null;
		return id != null ? id : parser.fail(path, "expected an id like \"mypack:name\"");
	}

	static boolean inRange(double value, double min, double max, boolean includeMin) {
		return value <= max && (includeMin ? value >= min : value > min);
	}

	static float number(JsonObject object, String key, float fallback, float max, String at, Parser parser) {
		if (!object.has(key)) return fallback;
		if (object.get(key) instanceof JsonPrimitive p && p.isNumber() && inRange(p.getAsFloat(), 0, max, true)) return p.getAsFloat();
		parser.fail(at + key, "expected a number, 0 to " + (int) max);
		return fallback;
	}

	static float number(JsonObject object, String key, float fallback, float min, float max, String at, Parser parser) {
		if (!object.has(key)) return fallback;
		if (object.get(key) instanceof JsonPrimitive p && p.isNumber() && inRange(p.getAsFloat(), min, max, true)) return p.getAsFloat();
		parser.fail(at + key, "expected a number, " + min + " to " + max);
		return fallback;
	}

	public static int whole(JsonObject object, String key, int fallback, int max, String at, Parser parser) {
		if (!object.has(key)) return fallback;
		if (object.get(key) instanceof JsonPrimitive p && Parser.whole(p) && p.getAsInt() >= 0 && p.getAsInt() <= max) return p.getAsInt();
		parser.fail(at + key, "expected whole ticks, 0 to " + max);
		return fallback;
	}

	public static boolean flag(JsonObject object, String key, boolean fallback, String at, Parser parser) {
		if (!object.has(key)) return fallback;
		if (object.get(key) instanceof JsonPrimitive p && p.isBoolean()) return p.getAsBoolean();
		parser.fail(at + key, "expected true or false");
		return fallback;
	}

	@Nullable
	public static <E extends Enum<E>> E enumOf(Class<E> type, String name) {
		for (E value : type.getEnumConstants()) {
			if (value.name().toLowerCase(Locale.ROOT).equals(name)) return value;
		}
		return null;
	}

	public static void unknownKeys(JsonObject object, Set<String> known, String at, Parser parser) {
		for (String key : object.keySet()) {
			if (!known.contains(key)) parser.fail(at + key, "unknown key '" + key + "'" + Parser.renamed(key, known));
		}
	}

	private Fields() {
	}
}
