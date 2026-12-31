package com.alexander.ucm.anim;

import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.move.Fields;
import com.alexander.ucm.script.Expr;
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
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

public record AnimationRows(List<AnimationEvent.Source> events, List<AnimationTicks.Source> ticks,
	List<AnimationHitbox.Source> hitboxes, Map<ResourceLocation, List<AnimationMovement>> movements,
	Map<ResourceLocation, List<AnimationWindow>> windows, Map<ResourceLocation, List<AnimationStop>> stops, Map<ResourceLocation, List<AnimationSkip>> skips, List<SkipCondition.Source> conditions,
	Map<ResourceLocation, List<AnimationCarry>> carries, Map<ResourceLocation, AnimationValues> values, Map<ResourceLocation, PlayRows.Source> perPlay) {
	private static final Set<String> KEYS = Set.of("events", "ticks", "hitboxes", "movement", "windows", "stops", "skips", "carry", "camera", "effects", "contacts", "values", "poses");
	private static final Set<String> SENT = Set.of("hitboxes", "movement", "windows", "stops", "skips", "carry", "camera", "effects", "contacts", "values", "poses");
	private static final Set<String> HITBOX_SENT = HitboxRow.KEYS.stream().filter(key -> !key.equals("actions") && !key.equals("target")).collect(Collectors.toUnmodifiableSet());

	public static AnimationRows parse(Map<ResourceLocation, JsonElement> files, Map<Where, Animation> spots, Set<ResourceLocation> keys,
		Map<ResourceLocation, EffectFile> effects, Set<ResourceLocation> effectFiles, List<LoadError> errors) {
		AnimationRows rows = new AnimationRows(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
			new HashMap<>(), new HashMap<>(), new HashMap<>(), new HashMap<>(), new ArrayList<>(), new HashMap<>(), new HashMap<>(), new HashMap<>());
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
				if (!animations.has(entry.getKey()))
					parser.fail(where, "there's no animation '" + entry.getKey() + "' in this file, renaming it in Blockbench leaves the old name here");
				else if (animation != null) {
					rows.entry(animation, entry.getValue(), where, keys, parser, errors);
					checkEffects(animation, entry.getValue(), where, effects, effectFiles, parser, errors);
				}
			});
		});
		rows.events.sort(Comparator.comparing(AnimationEvent.Source::time));
		return rows;
	}

	private void entry(Animation animation, JsonElement json, Where where, Set<ResourceLocation> keys, Parser parser, List<LoadError> errors) {
		if (!(json instanceof JsonObject object)) {
			parser.fail(where, "expected an object like {\"events\": {}}");
			return;
		}
		Fields.unknownKeys(object, KEYS, where.path() + ".", parser);
		PlayRows.Source source = PlayRows.Source.of(animation, object, where);
		if (source != null) {
			perPlay.put(animation.id(), source);
			object = source.standIns();
		}
		if (object.has("events")) AnimationEvent.parse(animation, object.get("events"), where.child("events"), parser, errors, events);
		if (object.has("ticks")) AnimationTicks.parse(animation, object.get("ticks"), where.child("ticks"), parser, errors, ticks);
		int before = hitboxes.size();
		if (object.has("hitboxes")) AnimationHitbox.parse(animation, object.get("hitboxes"), where.child("hitboxes"), parser, errors, hitboxes);
		if (object.has("movement")) movements.put(animation.id(), AnimationMovement.parse(animation, object.get("movement"), where.child("movement"), parser, errors));
		if (object.has("windows")) windows.put(animation.id(), AnimationWindow.parse(animation, object.get("windows"), where.child("windows"), parser, errors));
		if (object.has("stops")) {
			Where at = where.child("stops");
			stops.put(animation.id(), AnimationStop.known(AnimationStop.parse(animation, object.get("stops"), at, parser, errors),
				object.get("stops"), at, keys, parser));
		}
		if (object.has("skips")) skips(animation, object.get("skips"), where.child("skips"), parser, errors);
		if (object.has("carry")) carries.put(animation.id(), AnimationCarry.parse(animation, object.get("carry"), where.child("carry"), parser, errors));
		// only clients use camera rows, parsed here to report mistakes
		if (object.has("camera")) AnimationCamera.parse(animation, object.get("camera"), where.child("camera"), parser, errors);
		if (!object.has("values")) return;
		Set<String> taken = new HashSet<>(Set.of("this", "level"));
		hitboxes.subList(before, hitboxes.size()).forEach(hitbox -> taken.add(hitbox.target()));
		values.put(animation.id(), AnimationValues.parse(object.get("values"), where.child("values"), taken, parser));
	}

	private void skips(Animation animation, JsonElement json, Where at, Parser parser, List<LoadError> errors) {
		List<AnimationSkip> rows = AnimationSkip.parse(animation, json, at, parser, errors);
		skips.put(animation.id(), rows);
		for (AnimationSkip row : rows) {
			if (row.when() != AnimationSkip.When.BLOCK) continue;
			Where when = (json instanceof JsonArray ? at.index(row.index()) : at).child("when");
			Expr value = parser.expr(HitboxRow.list(json).get(row.index()).getAsJsonObject().get("when"), when);
			if (value != null) conditions.add(new SkipCondition.Source(animation.id(), row.index(), when, value));
		}
	}

	// only clients run effect and contact rows, parsed here to report mistakes
	private static void checkEffects(Animation animation, JsonElement json, Where where, Map<ResourceLocation, EffectFile> effects,
		Set<ResourceLocation> effectFiles, Parser parser, List<LoadError> errors) {
		if (!(json instanceof JsonObject object)) return;
		if (object.has("effects")) {
			PlayRows.Source source = PlayRows.Source.of(animation, object, where);
			JsonElement rows = (source == null ? object : source.standIns()).get("effects");
			AnimationEffect.parse(animation, rows, where.child("effects"), parser, errors,
				(row, at) -> checkEffect(row.effect(), row.values(), at, effects, effectFiles, parser));
		}
		if (object.has("contacts")) {
			AnimationContact.parse(animation, object.get("contacts"), where.child("contacts"), parser, errors,
				(row, at) -> checkEffect(row.effect(), row.values(), at, effects, effectFiles, parser));
		}
	}

	private static void checkEffect(ResourceLocation effect, Map<String, Float> values, Where at, Map<ResourceLocation, EffectFile> effects,
		Set<ResourceLocation> effectFiles, Parser parser) {
		EffectFile file = effects.get(effect);
		if (file == null) {
			parser.fail(at.child("effect"), EffectFile.unknown(effect, effectFiles));
			return;
		}
		values.keySet().forEach(name -> {
			if (!file.values().defaults().containsKey(name)) parser.fail(at.child("values").child(name), effect + " has no value '" + name + "'");
		});
	}

	interface Rows<T> {
		List<T> parse(Animation animation, JsonElement json, Where at, Parser parser, List<LoadError> errors);
	}

	interface Entry {
		void take(Animation animation, JsonObject entry, Where where);
	}

	static void entries(Map<ResourceLocation, JsonElement> files, Map<Where, Animation> spots, Entry each) {
		files.forEach((file, json) -> {
			if (!(json instanceof JsonObject root) || !(root.get("ucm") instanceof JsonObject entries)) return;
			entries.entrySet().forEach(entry -> {
				Animation animation = spots.get(new Where(file, "animations").child(entry.getKey()));
				if (animation != null && entry.getValue() instanceof JsonObject object) each.take(animation, object, new Where(file, "ucm").child(entry.getKey()));
			});
		});
	}

	static <T> Map<ResourceLocation, List<T>> load(Map<ResourceLocation, JsonElement> files, Map<Where, Animation> spots, String key, Rows<T> parsed) {
		Map<ResourceLocation, List<T>> rows = new HashMap<>();
		List<LoadError> errors = new ArrayList<>();
		entries(files, spots, (animation, entry, where) -> {
			if (entry.has(key)) rows.put(animation.id(), parsed.parse(animation, entry.get(key), where.child(key), new Parser(where.file(), errors), errors));
		});
		return rows;
	}

	interface Row<T> {
		T parse(JsonObject object, int index, Where where);
	}

	static <T> List<T> rows(JsonElement json, Where at, Set<String> keys, String example, Parser parser, List<LoadError> errors, Row<T> row) {
		List<T> rows = new ArrayList<>();
		List<JsonElement> list = HitboxRow.list(json);
		for (int i = 0; i < list.size(); i++) {
			Where where = json instanceof JsonArray ? at.index(i) : at;
			if (!(list.get(i) instanceof JsonObject object)) {
				parser.fail(where, "expected a row like " + example);
				continue;
			}
			int before = errors.size();
			Fields.unknownKeys(object, keys, where.path() + ".", parser);
			T parsed = row.parse(object, i, where);
			if (errors.size() == before) rows.add(parsed);
		}
		return List.copyOf(rows);
	}

	static float time(JsonObject object, String key, Animation animation, Where where, Parser parser) {
		if (object.get(key) instanceof JsonPrimitive p && p.isNumber() && p.getAsFloat() >= 0 && p.getAsFloat() <= animation.length()) return p.getAsFloat();
		if (PlayRows.worksOut(object.get(key))) parser.fail(where.child(key), PlayRows.FIXED_TIME);
		else parser.fail(where.child(key), object.has(key) ? "expected seconds inside the animation, 0 to " + animation.length() : "missing \"" + key + "\"");
		return Float.NaN;
	}

	// allowlist so a typo can't leak server actions to clients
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
		PlayRows.hide(entry);
		sent(entry, "hitboxes", row -> {
			JsonObject hitbox = whole(row, HitboxRow.KEYS);
			hitbox.keySet().retainAll(HITBOX_SENT);
			return hitbox;
		});
		sent(entry, "movement", row -> whole(row, AnimationMovement.KEYS));
		sent(entry, "stops", row -> whole(row, AnimationStop.KEYS));
		sent(entry, "skips", row -> AnimationSkip.forClients(whole(row, AnimationSkip.KEYS)));
		sent(entry, "carry", row -> whole(row, AnimationCarry.KEYS));
		sent(entry, "camera", row -> whole(row, AnimationCamera.KEYS));
		sent(entry, "effects", row -> effectRow(row, AnimationEffect.KEYS));
		sent(entry, "contacts", row -> effectRow(row, AnimationContact.KEYS));
		if (entry.get("windows") instanceof JsonObject windows) {
			// a typo'd window would exist on clients but not the server
			windows.entrySet().removeIf(window -> !(window.getValue() instanceof JsonObject object) || !AnimationWindow.KEYS.containsAll(object.keySet()));
		} else {
			entry.remove("windows");
		}
		if (entry.get("values") instanceof JsonObject values)
			values.entrySet().removeIf(value -> !(value.getValue() instanceof JsonPrimitive p) || p.isString());
		else entry.remove("values");
		return !entry.isEmpty();
	}

	private static void sent(JsonObject entry, String key, UnaryOperator<JsonElement> row) {
		if (entry.get(key) instanceof JsonArray rows) {
			rows.asList().replaceAll(row);
		} else if (entry.has(key)) {
			entry.add(key, row.apply(entry.get(key)));
		}
	}

	// blocks stay on the server
	private static JsonObject effectRow(JsonElement row, Set<String> keys) {
		JsonObject effect = whole(row, keys);
		return effect.get("effect") instanceof JsonPrimitive p && p.isString() ? effect : new JsonObject();
	}

	// typo rows become empty so the others keep their index
	private static JsonObject whole(JsonElement row, Set<String> keys) {
		return row instanceof JsonObject object && keys.containsAll(object.keySet()) ? object : new JsonObject();
	}
}
