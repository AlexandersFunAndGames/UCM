package com.alexander.ucm.data;

import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Set;

record PhaseSource(String name, int duration, boolean windup) {
	private static final Set<String> PHASE_KEYS = Set.of("name", "duration", "windup", "until", "start", "tick");

	@Nullable
	static PhaseSource parse(JsonElement json, String path, boolean last, Set<String> names, Map<String, Expr> roots, Parser parser) {
		if (!(json instanceof JsonObject object)) return parser.fail(path, "expected an object");
		for (String key : object.keySet()) {
			if (!PHASE_KEYS.contains(key)) parser.fail(path + "." + key, "unknown key '" + key + "'");
		}
		String name = object.get("name") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
		if (name.isEmpty()) parser.fail(path + ".name", "expected a phase name");
		else if (!names.add(name)) parser.fail(path + ".name", "there's already a phase named '" + name + "'");

		int duration = -1;
		if (object.get("duration") instanceof JsonPrimitive p && p.isNumber() && p.getAsDouble() > 0 && p.getAsDouble() <= Scripts.MAX_SECONDS) {
			duration = Math.max(1, (int) Math.round(p.getAsDouble() * 20));
		} else if (object.has("duration")) {
			parser.fail(path + ".duration", "expected seconds, more than 0 and up to " + Scripts.MAX_SECONDS);
		}
		if (!object.has("duration") && !object.has("until") && !last) {
			parser.fail(path, "needs a \"duration\" or \"until\", only the last phase can run without an end");
		}

		boolean windup = false;
		if (object.get("windup") instanceof JsonPrimitive p && p.isBoolean()) windup = p.getAsBoolean();
		else if (object.has("windup")) parser.fail(path + ".windup", "expected true or false");

		for (String key : List.of("until", "start", "tick")) {
			if (object.has(key)) roots.put(path + "." + key, parser.expr(object.get(key), path + "." + key));
		}
		return new PhaseSource(name, duration, windup);
	}
}
