package com.alexander.ucm.data;

import com.alexander.ucm.ai.Activities;
import com.alexander.ucm.ai.AiEdit;
import com.alexander.ucm.event.EntityFilter;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.datafixers.util.Pair;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.pathfinder.PathType;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

final class AiFile {
	private static final Set<String> AI_KEYS = Set.of("entities", "remove", "brain", "set_priority", "path_malus", "can_open_doors", "can_pass_doors", "can_float");
	private static final Set<String> ACTIVITY_KEYS = Set.of("remove", "before", "after", "requires");
	private static final Map<String, MemoryStatus> MEMORY_STATUSES = Map.of("present", MemoryStatus.VALUE_PRESENT,
		"absent", MemoryStatus.VALUE_ABSENT, "registered", MemoryStatus.REGISTERED);
	private static final Map<String, PathType> PATH_TYPES = Arrays.stream(PathType.values())
		.collect(Collectors.toMap(type -> type.name().toLowerCase(Locale.ROOT), Function.identity()));

	@Nullable
	static AiEdit parse(ResourceLocation file, JsonElement json, List<LoadError> errors, List<LoadError> warnings) {
		Parser parser = new Parser(file, errors);
		if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");
		for (String key : object.keySet()) {
			if (!AI_KEYS.contains(key)) parser.fail(key, "unknown key '" + key + "'");
		}
		EntityFilter filter = object.has("entities") ? EventSource.filter(object.get("entities"), parser) : parser.fail("entities", "missing \"entities\"");

		List<String> remove = new ArrayList<>();
		if (object.get("remove") instanceof JsonArray list) {
			for (int i = 0; i < list.size(); i++) {
				if (list.get(i) instanceof JsonPrimitive p && p.isString() && !p.getAsString().isEmpty()) remove.add(p.getAsString());
				else parser.fail("remove[" + i + "]", "expected a goal class name like \"MoveThroughVillageGoal\"");
			}
		} else if (object.has("remove")) {
			parser.fail("remove", "expected a list of goal class names");
		}

		List<String> brain = new ArrayList<>();
		Map<Activity, Activities.Edit> activities = new LinkedHashMap<>();
		if (object.get("brain") instanceof JsonObject declared) {
			for (String key : declared.keySet()) {
				if (!key.equals("remove") && !key.equals("activities")) parser.fail("brain." + key, "unknown key '" + key + "'");
			}
			if (declared.get("remove") instanceof JsonArray list) {
				for (int i = 0; i < list.size(); i++) {
					if (list.get(i) instanceof JsonPrimitive p && p.isString() && !p.getAsString().isEmpty()) brain.add(p.getAsString());
					else parser.fail("brain.remove[" + i + "]", "expected a behavior name like \"MeleeAttack\" or \"fight/MeleeAttack\"");
				}
			} else if (declared.has("remove")) {
				parser.fail("brain.remove", "expected a list of behavior names");
			}
			if (declared.get("activities") instanceof JsonObject edits) {
				edits.entrySet().forEach(entry -> activityEdit(entry.getKey(), entry.getValue(), parser, activities));
			} else if (declared.has("activities")) {
				parser.fail("brain.activities", "expected an object like {\"minecraft:fight\": {\"remove\": true}}");
			}
		} else if (object.has("brain")) {
			parser.fail("brain", "expected an object like {\"remove\": [\"MeleeAttack\"]}");
		}

		Map<String, Integer> priorities = new LinkedHashMap<>();
		if (object.get("set_priority") instanceof JsonObject declared) {
			declared.entrySet().forEach(entry -> {
				if (entry.getValue() instanceof JsonPrimitive p && Parser.whole(p)) priorities.put(entry.getKey(), p.getAsInt());
				else parser.fail("set_priority." + entry.getKey(), "expected a whole number");
			});
		} else if (object.has("set_priority")) {
			parser.fail("set_priority", "expected an object like {\"ZombieAttackGoal\": 3}");
		}

		Map<PathType, Float> malus = new EnumMap<>(PathType.class);
		if (object.get("path_malus") instanceof JsonObject declared) {
			declared.entrySet().forEach(entry -> {
				PathType type = PATH_TYPES.get(entry.getKey());
				if (type == null) parser.fail("path_malus." + entry.getKey(), "unknown path type '" + entry.getKey() + "'");
				else if (entry.getValue() instanceof JsonPrimitive p && p.isNumber() && Float.isFinite(p.getAsFloat())) malus.put(type, p.getAsFloat());
				else parser.fail("path_malus." + entry.getKey(), "expected a number, -1 blocks it");
			});
		} else if (object.has("path_malus")) {
			parser.fail("path_malus", "expected an object like {\"water\": 8}");
		}

		Boolean openDoors = flag(object, "can_open_doors", parser);
		Boolean passDoors = flag(object, "can_pass_doors", parser);
		Boolean canFloat = flag(object, "can_float", parser);
		return parser.failed() ? null : new AiEdit(file, filter, List.copyOf(remove), List.copyOf(brain), activities,
			priorities, malus, openDoors, passDoors, canFloat, warnings);
	}

	private static void activityEdit(String key, JsonElement json, Parser parser, Map<Activity, Activities.Edit> activities) {
		String at = "brain.activities." + key;
		ResourceLocation id = ResourceLocation.tryParse(key);
		if (id == null) {
			parser.fail(at, "expected an activity id like \"minecraft:fight\"");
			return;
		}
		if (!(json instanceof JsonObject declared)) {
			parser.fail(at, "expected an object like {\"remove\": true} or {\"before\": \"minecraft:fight\"}");
			return;
		}
		for (String field : declared.keySet()) {
			if (!ACTIVITY_KEYS.contains(field)) parser.fail(at + "." + field, "unknown key '" + field + "'");
		}
		boolean added = !BuiltInRegistries.ACTIVITY.containsKey(id);
		if (declared.has("remove")) {
			if (declared.size() > 1) parser.fail(at + ".remove", "remove can't be combined with before, after or requires");
			if (added) parser.fail(at + ".remove", "there's no activity " + id + " to remove");
			if (!(declared.get("remove") instanceof JsonPrimitive p && p.isBoolean())) parser.fail(at + ".remove", "expected true or false");
			else activities.put(Activities.of(id), new Activities.Edit(p.getAsBoolean(), null, false, null, false));
			return;
		}
		if (declared.has("before") && declared.has("after")) {
			parser.fail(at, "use before or after, not both");
			return;
		}
		String side = declared.has("after") ? "after" : "before";
		Activity anchor = null;
		if (declared.has(side)) {
			ResourceLocation anchorId = declared.get(side) instanceof JsonPrimitive p && p.isString() ? ResourceLocation.tryParse(p.getAsString()) : null;
			if (anchorId == null) parser.fail(at + "." + side, "expected an activity id like \"minecraft:fight\"");
			else if (anchorId.equals(id)) parser.fail(at + "." + side, "an activity can't go " + side + " itself");
			else anchor = Activities.of(anchorId);
		} else if (added) {
			parser.fail(at, "new activity " + id + " needs \"before\" or \"after\" to know where it goes");
		}
		List<Pair<MemoryModuleType<?>, MemoryStatus>> requires = null;
		if (declared.get("requires") instanceof JsonObject memories) {
			requires = new ArrayList<>();
			for (Map.Entry<String, JsonElement> entry : memories.entrySet()) {
				String memoryAt = at + ".requires." + entry.getKey();
				ResourceLocation memoryId = ResourceLocation.tryParse(entry.getKey());
				MemoryModuleType<?> memory = memoryId == null ? null : BuiltInRegistries.MEMORY_MODULE_TYPE.getOptional(memoryId).orElse(null);
				MemoryStatus status = entry.getValue() instanceof JsonPrimitive p && p.isString() ? MEMORY_STATUSES.get(p.getAsString()) : null;
				if (memory == null) parser.fail(memoryAt, "unknown memory '" + entry.getKey() + "'");
				else if (status == null) parser.fail(memoryAt, "expected \"present\", \"absent\" or \"registered\"");
				else requires.add(Pair.of(memory, status));
			}
		} else if (declared.has("requires")) {
			parser.fail(at + ".requires", "expected an object like {\"minecraft:attack_target\": \"present\"}");
		}
		activities.put(Activities.of(id), new Activities.Edit(false, anchor, side.equals("after"), requires == null ? null : List.copyOf(requires), added));
	}

	@Nullable
	private static Boolean flag(JsonObject object, String key, Parser parser) {
		if (object.get(key) instanceof JsonPrimitive p && p.isBoolean()) return p.getAsBoolean();
		return object.has(key) ? parser.fail(key, "expected true or false") : null;
	}

	private AiFile() {
	}
}
