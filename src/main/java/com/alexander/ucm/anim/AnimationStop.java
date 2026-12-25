package com.alexander.ucm.anim;

import com.alexander.ucm.input.PackKey;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;
import java.util.Set;

public record AnimationStop(int index, float from, float to, Move.Trigger input) {
	static final Set<String> KEYS = Set.of("from", "to", "input");
	private static final Set<Move.Trigger> INPUTS = Set.of(Move.Trigger.CLICK, Move.Trigger.USE, Move.Trigger.KEY_1, Move.Trigger.KEY_2, Move.Trigger.KEY_3, Move.Trigger.KEY_4);

	public static Map<ResourceLocation, List<AnimationStop>> load(Map<ResourceLocation, JsonElement> files, Map<Where, Animation> spots) {
		return AnimationRows.load(files, spots, "stops", AnimationStop::parse);
	}

	static List<AnimationStop> parse(Animation animation, JsonElement json, Where at, Parser parser, List<LoadError> errors) {
		return AnimationRows.rows(json, at, KEYS, "{\"from\": 0.5, \"input\": \"use\"}", parser, errors, (object, index, where) -> {
			float from = AnimationRows.time(object, "from", animation, where, parser),
				to = object.has("to") ? AnimationRows.time(object, "to", animation, where, parser) : animation.length();
			if (from >= to) {
				if (object.has("to")) parser.fail(where.child("to"), "has to be above \"from\"");
				else parser.fail(where.child("from"), "has to be before the animation's end");
			}
			Move.Trigger input = object.get("input") instanceof JsonPrimitive p && p.isString() ? Move.Trigger.parse(p.getAsString()) : null;
			if (input == null || input.key() == null && !INPUTS.contains(input))
				parser.fail(where.child("input"),
				object.has("input") ? "expected \"click\", \"use\", \"key_1\" to \"key_4\" or the id of a key like \"mypack:dodge\"" : "missing \"input\"");
			return new AnimationStop(index, from, to, input);
		});
	}

	static List<AnimationStop> known(List<AnimationStop> rows, JsonElement json, Where at, Set<ResourceLocation> keys, Parser parser) {
		return rows.stream().filter(row -> {
			ResourceLocation key = row.input.key();
			if (key == null || keys.contains(key)) return true;
			parser.fail((json instanceof JsonArray ? at.index(row.index) : at).child("input"), PackKey.unknown(key));
			return false;
		}).toList();
	}

	public boolean holds(double time) {
		return time >= from && time <= to;
	}
}
