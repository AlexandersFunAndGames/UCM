package com.alexander.ucm.anim;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

public final class GeckoJson {
	private static final Pattern NAN = Pattern.compile("(?i)\\bnan\\b");

	public static JsonObject copy(JsonObject json, Animation.Original original, Set<String> unknown) {
		JsonObject copy = json.deepCopy();
		JsonObject from = new JsonObject();
		from.addProperty("file", original.file().toString());
		from.addProperty("animation", original.animation());
		copy.add("copy_of", from);
		copy.addProperty("override_previous_animation", !original.recorded());
		if (copy.get("loop") instanceof JsonPrimitive loop && loop.isString()) {
			switch (loop.getAsString()) {
				case "loop", "true" -> copy.addProperty("loop", true);
				case "play_once", "false" -> copy.addProperty("loop", false);
			}
		}
		if (copy.get("bones") instanceof JsonObject bones) copy.add("bones", mended(bones));
		channels(copy, channel -> {
			if (channel.has("vector")) return channel.get("vector");
			JsonObject keys = new JsonObject();
			channel.entrySet().forEach(key -> keys.add(key.getKey(), key.getValue() instanceof JsonObject value ? key(value, unknown) : key.getValue()));
			return keys;
		});
		return copy;
	}

	// blockbench can leave a lone "-" or NaN in formulas, both are 0
	private static JsonElement mended(JsonElement value) {
		if (value instanceof JsonObject object) {
			object.entrySet().forEach(entry -> entry.setValue(mended(entry.getValue())));
		} else if (value instanceof JsonArray array) {
			for (int i = 0; i < array.size(); i++) array.set(i, mended(array.get(i)));
		} else if (value instanceof JsonPrimitive formula && formula.isString()) {
			String text = formula.getAsString();
			if (text.isBlank() || text.strip().equals("-")) return new JsonPrimitive(0);
			return new JsonPrimitive(NAN.matcher(text).replaceAll("0"));
		}
		return value;
	}

	private static JsonObject key(JsonObject key, Set<String> unknown) {
		JsonObject copy = new JsonObject();
		if (key.has("vector")) {
			copy.add("vector", key.get("vector"));
			if (key.has("easing")) ease(copy, key.get("easing"), key.get("easingArgs"), unknown);
			return copy;
		}
		// lerp_mode eases into post, a pre only adds 1ms between
		if (key.has("post") && !key.has("pre") && key.has("lerp_mode")) {
			copy.add("vector", vector(key.get("post")));
			ease(copy, key.get("lerp_mode"), null, unknown);
			return copy;
		}
		for (String side : new String[] {"pre", "post"}) {
			if (key.has(side)) copy.add(side, vector(key.get(side)));
		}
		return copy;
	}

	private static void ease(JsonObject key, JsonElement easing, JsonElement args, Set<String> unknown) {
		String name = easing instanceof JsonPrimitive p ? p.getAsString() : easing.toString();
		if (Easing.byName(name) == null) {
			unknown.add(name);
			return;
		}
		key.addProperty("easing", name);
		if (args != null) key.add("easingArgs", args);
	}

	// geckolib skips easing on pre/post keys and wants three numbers
	public static JsonObject toGecko(JsonObject copy) {
		JsonObject json = copy.deepCopy();
		channels(json, channel -> {
			if (channel.has("vector")) return axes(channel);
			JsonObject keys = new JsonObject();
			for (Map.Entry<String, JsonElement> entry : channel.entrySet()) {
				// geckolib reads a time like " 1" as 0
				BigDecimal time = new BigDecimal(Float.toString(Float.parseFloat(entry.getKey())));
				if (!(entry.getValue() instanceof JsonObject key)) {
					keys.add(text(time), axes(entry.getValue()));
					continue;
				}
				for (String side : new String[] {"vector", "pre", "post"}) {
					if (key.has(side)) key.add(side, axes(key.get(side)));
				}
				if (key.has("easing") && !key.has("vector")) split(keys, time, key);
				else keys.add(text(time), key);
			}
			return keys;
		});
		return json;
	}

	private static void split(JsonObject keys, BigDecimal time, JsonObject key) {
		JsonObject eased = new JsonObject();
		eased.add("vector", key.has("pre") ? key.get("pre") : key.get("post"));
		eased.add("easing", key.get("easing"));
		if (key.has("easingArgs")) eased.add("easingArgs", key.get("easingArgs"));
		if (!key.has("pre") || !key.has("post")) {
			keys.add(text(time), eased);
			return;
		}
		BigDecimal before = time.subtract(new BigDecimal("0.001"));
		if (before.signum() > 0) keys.add(text(before), eased);
		keys.add(text(time), key.get("post"));
	}

	private static String text(BigDecimal time) {
		return time.stripTrailingZeros().toPlainString();
	}

	private static JsonElement axes(JsonElement value) {
		if (value instanceof JsonObject object) return axes(object.get("vector"));
		if (!(value instanceof JsonPrimitive)) return value;
		JsonArray axes = new JsonArray();
		for (int i = 0; i < 3; i++) axes.add(value);
		return axes;
	}

	private static JsonElement vector(JsonElement value) {
		return value instanceof JsonObject object && object.has("vector") ? object.get("vector") : value;
	}

	private static void channels(JsonObject json, Function<JsonObject, JsonElement> change) {
		if (!(json.get("bones") instanceof JsonObject bones)) return;
		for (String bone : bones.keySet()) {
			if (!(bones.get(bone) instanceof JsonObject channels)) continue;
			for (Animations.Kind kind : Animations.Kind.values()) {
				if (channels.get(kind.key()) instanceof JsonObject channel) channels.add(kind.key(), change.apply(channel));
			}
		}
	}

	private GeckoJson() {
	}
}
