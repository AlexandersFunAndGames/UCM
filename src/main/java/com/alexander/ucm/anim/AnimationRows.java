package com.alexander.ucm.anim;

import com.alexander.ucm.move.Fields;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

public record AnimationRows(List<AnimationEvent.Source> events, List<AnimationTicks.Source> ticks, List<AnimationHitbox.Source> hitboxes, Map<ResourceLocation, List<AnimationMovement>> movements,
	Map<ResourceLocation, List<AnimationWindow>> windows, Map<ResourceLocation, AnimationValues> values) {
	private static final Set<String> KEYS = Set.of("events", "ticks", "hitboxes", "movement", "windows", "values");
	private static final Set<String> SENT = Set.of("hitboxes", "movement", "windows");
	private static final Set<String> HITBOX_SENT = HitboxRow.KEYS.stream().filter(key -> !key.equals("actions") && !key.equals("target")).collect(Collectors.toUnmodifiableSet());

	public static AnimationRows parse(Map<ResourceLocation, JsonElement> files, Map<Where, Animation> spots, List<LoadError> errors) {
		AnimationRows rows = new AnimationRows(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new HashMap<>(), new HashMap<>(), new HashMap<>());
		new TreeMap<>(files).forEach((file, json) -> {
			if (!(json instanceof JsonObject root) || !(root.get("animations") instanceof JsonObject animations) || !root.has("ucm")) return;
			Parser parser = new Parser(file, errors);
			if (!(root.get("ucm") instanceof JsonObject entries)) {
				parser.fail("ucm", "expected an object like {\"animation.zombie.slam\": {\"events\": {}}}");
				return;
			}
			entries.entrySet().forEach(entry -> {
				Where where = new Where(file, "ucm").child(entry.getKey());
				Animation animation = spots.get(new Where(file, "animations").child(entry.getKey()));
				if (!animations.has(entry.getKey())) parser.fail(where, "there's no animation '" + entry.getKey() + "' in this file, renaming it in Blockbench leaves the old name here");
				else if (animation != null) rows.entry(animation, entry.getValue(), where, parser, errors);
			});
		});
		rows.events.sort(Comparator.comparing(AnimationEvent.Source::time));
		return rows;
	}

	private void entry(Animation animation, JsonElement json, Where where, Parser parser, List<LoadError> errors) {
		if (!(json instanceof JsonObject object)) {
			parser.fail(where, "expected an object like {\"events\": {}}");
			return;
		}
		Fields.unknownKeys(object, KEYS, where.path() + ".", parser);
		if (object.has("events")) AnimationEvent.parse(animation, object.get("events"), where.child("events"), parser, errors, events);
		if (object.has("ticks")) AnimationTicks.parse(animation, object.get("ticks"), where.child("ticks"), parser, errors, ticks);
		int before = hitboxes.size();
		if (object.has("hitboxes")) AnimationHitbox.parse(animation, object.get("hitboxes"), where.child("hitboxes"), parser, errors, hitboxes);
		if (object.has("movement")) movements.put(animation.id(), AnimationMovement.parse(animation, object.get("movement"), where.child("movement"), parser, errors));
		if (object.has("windows")) windows.put(animation.id(), AnimationWindow.parse(animation, object.get("windows"), where.child("windows"), parser, errors));
		if (!object.has("values")) return;
		Set<String> taken = new HashSet<>(Set.of("this", "level"));
		hitboxes.subList(before, hitboxes.size()).forEach(hitbox -> taken.add(hitbox.target()));
		values.put(animation.id(), AnimationValues.parse(object.get("values"), where.child("values"), taken, parser));
	}

	interface Rows<T> {
		List<T> parse(Animation animation, JsonElement json, Where at, Parser parser, List<LoadError> errors);
	}

	static <T> Map<ResourceLocation, List<T>> load(Map<ResourceLocation, JsonElement> files, Map<Where, Animation> spots, String key, Rows<T> parsed) {
		Map<ResourceLocation, List<T>> rows = new HashMap<>();
		List<LoadError> errors = new ArrayList<>();
		files.forEach((file, json) -> {
			if (!(json instanceof JsonObject root) || !(root.get("ucm") instanceof JsonObject entries)) return;
			Parser parser = new Parser(file, errors);
			entries.entrySet().forEach(entry -> {
				Animation animation = spots.get(new Where(file, "animations").child(entry.getKey()));
				if (animation == null || !(entry.getValue() instanceof JsonObject object) || !object.has(key)) return;
				Where where = new Where(file, "ucm").child(entry.getKey()).child(key);
				rows.put(animation.id(), parsed.parse(animation, object.get(key), where, parser, errors));
			});
		});
		return rows;
	}

	static float time(JsonObject object, String key, Animation animation, Where where, Parser parser) {
		if (object.get(key) instanceof JsonPrimitive p && p.isNumber() && p.getAsFloat() >= 0 && p.getAsFloat() <= animation.length()) return p.getAsFloat();
		parser.fail(where.child(key), object.has(key) ? "expected seconds inside the animation, 0 to " + animation.length() : "missing \"" + key + "\"");
		return Float.NaN;
	}

	public static JsonElement forClients(JsonElement file) {
		JsonElement sent = file.deepCopy();
		if (!(sent instanceof JsonObject root) || !root.has("ucm")) return sent;
		if (root.get("ucm") instanceof JsonObject entries) {
			entries.entrySet().removeIf(entry -> !(entry.getValue() instanceof JsonObject object) || !strip(object));
			if (!entries.isEmpty()) return root;
		}
		root.remove("ucm");
		return root;
	}

	private static boolean strip(JsonObject entry) {
		entry.keySet().retainAll(SENT);
		known(entry, "hitboxes", HITBOX_SENT);
		known(entry, "movement", AnimationMovement.KEYS);
		if (entry.get("windows") instanceof JsonObject windows) {
			windows.entrySet().removeIf(window -> !(window.getValue() instanceof JsonObject object) || !AnimationWindow.KEYS.containsAll(object.keySet()));
		} else {
			entry.remove("windows");
		}
		return !entry.isEmpty();
	}

	private static void known(JsonObject entry, String key, Set<String> keys) {
		if (entry.get(key) instanceof JsonArray rows) {
			for (int i = 0; i < rows.size(); i++) rows.set(i, known(rows.get(i), keys));
		} else if (entry.has(key)) {
			entry.add(key, known(entry.get(key), keys));
		}
	}

	private static JsonObject known(JsonElement row, Set<String> keys) {
		if (!(row instanceof JsonObject object)) return new JsonObject();
		object.keySet().retainAll(keys);
		return object;
	}
}
