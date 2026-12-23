package com.alexander.ucm.anim;

import com.alexander.ucm.move.Fields;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public record AnimationRows(List<AnimationEvent.Source> events, List<AnimationHitbox.Source> hitboxes, Map<ResourceLocation, AnimationValues> values) {
	private static final Set<String> KEYS = Set.of("events", "hitboxes", "values");

	public static AnimationRows parse(Map<ResourceLocation, JsonElement> files, Map<Where, Animation> spots, List<LoadError> errors) {
		AnimationRows rows = new AnimationRows(new ArrayList<>(), new ArrayList<>(), new HashMap<>());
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
		int before = hitboxes.size();
		if (object.has("hitboxes")) AnimationHitbox.parse(animation, object.get("hitboxes"), where.child("hitboxes"), parser, errors, hitboxes);
		if (!object.has("values")) return;
		Set<String> taken = new HashSet<>(Set.of("this", "level"));
		hitboxes.subList(before, hitboxes.size()).forEach(hitbox -> taken.add(hitbox.target()));
		values.put(animation.id(), AnimationValues.parse(object.get("values"), where.child("values"), taken, parser));
	}
}
