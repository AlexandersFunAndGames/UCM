package com.alexander.ucm.data;

import com.alexander.ucm.ai.Activities;
import com.alexander.ucm.event.EntityFilter;
import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.schedule.Activity;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record GoalSource(EntityFilter filter, boolean target, @Nullable Activity activity, int priority, EnumSet<Goal.Flag> flags, boolean replaceable,
	boolean pauseBrain, int cooldown, Map<String, ValueType> state, List<PhaseSource> phases, Map<String, Expr> roots) {
	private static final Set<String> GOAL_KEYS = Set.of("entities", "selector", "activity", "priority", "flags", "replaceable", "pause_brain", "cooldown", "state",
		"can_start", "can_continue", "phases", "start", "tick", "stop");
	private static final Map<String, Goal.Flag> FLAGS = Map.of("move", Goal.Flag.MOVE, "look", Goal.Flag.LOOK, "jump", Goal.Flag.JUMP, "target", Goal.Flag.TARGET);
	public static final Set<String> GOAL_CONTEXT = Set.of("this", "level", "target", "time", "phase", "interrupted");

	@Nullable
	static GoalSource parse(ResourceLocation file, JsonElement json, Map<ResourceLocation, ValueType> types, Parser parser) {
		if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");
		for (String key : object.keySet()) {
			if (!GOAL_KEYS.contains(key)) parser.fail(key, "unknown key '" + key + "'" + Parser.renamed(key, GOAL_KEYS));
		}

		EntityFilter filter = object.has("entities") ? EventSource.filter(object.get("entities"), parser) : parser.fail("entities", "missing \"entities\"");

		boolean target = false;
		boolean brain = false;
		if (object.has("selector")) {
			String selector = object.get("selector") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
			if (selector.equals("target")) target = true;
			else if (selector.equals("brain")) brain = true;
			else if (!selector.equals("goal")) parser.fail("selector", "expected \"goal\", \"target\" or \"brain\"");
		}

		Activity activity = null;
		if (brain) {
			ResourceLocation id = object.get("activity") instanceof JsonPrimitive p && p.isString() ? ResourceLocation.tryParse(p.getAsString()) : null;
			if (id != null) activity = Activities.of(id);
			else parser.fail("activity", object.has("activity") ? "expected an activity id like \"minecraft:fight\"" : "missing \"activity\"");
			for (String key : List.of("flags", "replaceable", "pause_brain")) {
				if (object.has(key)) parser.fail(key, "brain behaviors don't use " + key);
			}
		} else if (object.has("activity")) {
			parser.fail("activity", "only brain behaviors have an activity, use \"selector\": \"brain\"");
		}

		int priority = 0;
		if (object.get("priority") instanceof JsonPrimitive p && Parser.whole(p)) priority = p.getAsInt();
		else parser.fail("priority", object.has("priority") ? "expected a whole number" : "missing \"priority\"");

		EnumSet<Goal.Flag> flags = EnumSet.noneOf(Goal.Flag.class);
		if (object.get("flags") instanceof JsonArray list) {
			for (int i = 0; i < list.size(); i++) {
				Goal.Flag flag = list.get(i) instanceof JsonPrimitive p && p.isString() ? FLAGS.get(p.getAsString()) : null;
				if (flag == null) parser.fail("flags[" + i + "]", "unknown flag " + list.get(i) + ", use move, look, jump or target");
				else flags.add(flag);
			}
		} else if (object.has("flags")) {
			parser.fail("flags", "expected a list like [\"move\", \"look\"]");
		}

		boolean replaceable = true;
		if (object.get("replaceable") instanceof JsonPrimitive p && p.isBoolean()) replaceable = p.getAsBoolean();
		else if (object.has("replaceable")) parser.fail("replaceable", "expected true or false");

		boolean pauseBrain = flags.contains(Goal.Flag.MOVE) || flags.contains(Goal.Flag.LOOK) || flags.contains(Goal.Flag.JUMP);
		if (object.get("pause_brain") instanceof JsonPrimitive p && p.isBoolean()) pauseBrain = p.getAsBoolean();
		else if (object.has("pause_brain")) parser.fail("pause_brain", "expected true or false");

		Map<String, Expr> roots = new LinkedHashMap<>();
		int cooldown = 0;
		JsonElement wait = object.get("cooldown");
		boolean variable = wait instanceof JsonPrimitive p && p.getAsString().startsWith("$");
		if (wait instanceof JsonPrimitive p && p.isNumber() && p.getAsDouble() >= 0 && p.getAsDouble() <= Scripts.MAX_SECONDS) {
			cooldown = (int) Math.round(p.getAsDouble() * 20);
		} else if (wait instanceof JsonObject || variable) {
			roots.put("cooldown", parser.expr(wait, "cooldown"));
		} else if (wait != null) {
			parser.fail("cooldown", "expected seconds, 0 to " + Scripts.MAX_SECONDS + ", or a block that gives a number");
		}

		Map<String, ValueType> state = new LinkedHashMap<>();
		if (object.get("state") instanceof JsonObject declared) {
			declared.entrySet().forEach(entry -> {
				ValueType type = FunctionSource.type(entry.getValue(), types, parser);
				if (!Parser.isName(entry.getKey())) parser.fail("state." + entry.getKey(), "expected a name like \"my_var\"");
				else if (GOAL_CONTEXT.contains(entry.getKey())) {
					parser.fail("state." + entry.getKey(), "$" + entry.getKey() + " is a variable every goal already has");
				} else if (type == null) parser.fail("state." + entry.getKey(), "unknown type " + entry.getValue());
				else state.put(entry.getKey(), type);
			});
		} else if (object.has("state")) {
			parser.fail("state", "expected an object like {\"hit\": \"boolean\"}");
		}

		if (object.has("can_start")) roots.put("can_start", parser.expr(object.get("can_start"), "can_start"));
		else parser.fail("can_start", "missing \"can_start\"");
		for (String key : List.of("can_continue", "start", "tick", "stop")) {
			if (object.has(key)) roots.put(key, parser.expr(object.get(key), key));
		}

		List<PhaseSource> phases = new ArrayList<>();
		if (object.get("phases") instanceof JsonArray list) {
			if (object.has("start") || object.has("tick")) parser.fail("phases", "use either \"phases\" or top-level \"start\" and \"tick\"");
			if (list.isEmpty()) parser.fail("phases", "needs at least one phase");
			Set<String> names = new HashSet<>();
			for (int i = 0; i < list.size(); i++) {
				PhaseSource phase = PhaseSource.parse(list.get(i), "phases[" + i + "]", i == list.size() - 1, names, roots, parser);
				if (phase != null) phases.add(phase);
			}
		} else if (object.has("phases")) {
			parser.fail("phases", "expected a list of phases");
		}
		return parser.failed() ? null : new GoalSource(filter, target, activity, priority,
			flags, replaceable, pauseBrain, cooldown, state, phases, roots);
	}
}
