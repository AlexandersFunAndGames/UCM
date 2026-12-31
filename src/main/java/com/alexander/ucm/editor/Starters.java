package com.alexander.ucm.editor;

import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;

import java.util.Set;

public final class Starters {
	public static String of(String folder) {
		return switch (folder) {
			case "events" -> "{\n\t\"trigger\": \"entity_hurt\",\n\t\"entities\": \"minecraft:zombie\",\n\t\"actions\": []\n}";
			case "functions" -> "{\n\t\"params\": {},\n\t\"body\": []\n}";
			case "overrides" -> "{\n\t\"target\": \"\",\n\t\"replace\": {}\n}";
			case "goals" -> "{\n\t\"entities\": \"minecraft:zombie\",\n\t\"priority\": 5,\n\t\"can_start\": false,\n\t\"tick\": []\n}";
			case "ai" -> "{\n\t\"entities\": \"minecraft:zombie\",\n\t\"remove\": []\n}";
			case "attacks" -> "{\n\t\"input\": \"click\",\n\t\"start\": [\n\t\t{\"type\": \"play_animation\", \"of\": \"$this\"}\n\t]\n}";
			case "data" -> "{\n\t\"type\": \"number\"\n}";
			case "tables" -> "{\n\t\"keys\": \"entity\",\n\t\"type\": \"number\",\n\t\"entries\": {}\n}";
			case "types" -> "{\n\t\"fields\": {\n\t\t\"value\": {\"type\": \"number\", \"default\": 0}\n\t}\n}";
			case "queries" -> "{\n\t\"value\": 0\n}";
			case "particles" -> "{\n\t\"texture\": \"minecraft:flame\",\n\t\"size\": 0.3,\n\t\"opacity_end\": 0,\n\t\"glow\": true,\n\t\"motion\": [0, 0.5, 0],\n\t\"lifetime\": 1.5\n}";
			case "effects" -> "{\n\t\"layers\": [\n\t\t{\"type\": \"sound\", \"sound\": \"minecraft:ui.button.click\"}\n\t]\n}";
			case "states" -> "{\n\t\"length\": 10\n}";
			case "weapons" -> "{\n\t\"items\": [\"minecraft:iron_sword\"]\n}";
			case "keys" -> "{\n\t\"name\": \"New keybind\"\n}";
			case "tags" -> "{\n\t\"values\": []\n}";
			default -> "{\n}";
		};
	}

	public static String damageType(ResourceLocation id) {
		return "{\n\t\"message_id\": \"%s\",\n\t\"scaling\": \"when_caused_by_living_non_player\",\n\t\"exhaustion\": 0.1\n}"
			.formatted(messageId(id));
	}

	// a copy with the same message_id would share the death message
	public static String copiedDamageType(String json, ResourceLocation id) {
		JsonObject root;
		try {
			root = GsonHelper.parse(json);
		} catch (JsonParseException e) {
			return json;
		}
		JsonObject type = root.get("neoforge:value") instanceof JsonObject value ? value : root;
		type.addProperty("message_id", messageId(id));
		return EditorFiles.pretty(root);
	}

	private static String messageId(ResourceLocation id) {
		return id.getNamespace() + "." + id.getPath().substring(DamageFiles.TYPES.length()).replace('/', '.');
	}

	public static String goal(String mob) {
		return """
			{
				"entities": "%s",
				"priority": 5,
				"cooldown": 3,
				"can_start": {"type": "and",
					"a": {"type": "get", "property": "on_ground", "of": "$this"},
					"b": {"type": "greater", "a": {"type": "list_size", "list": {"type": "nearby", "at": "$this", "radius": 16, "filter": "minecraft:player"}}, "b": 0}
				},
				"can_continue": false,
				"start": [
					{"type": "set", "property": "motion_y", "of": "$this", "value": 0.42},
					{"type": "play_sound", "sound": "minecraft:entity.slime.jump", "at": "$this"}
				]
			}""".formatted(mob);
	}

	// a command is the only action that also works for level triggers
	public static String event(String trigger, String who, String name) {
		Trigger on = Triggers.REGISTRY.get(Parser.id(trigger));
		boolean world = on.self() == ValueType.WORLD;
		String show = "{\"type\": \"command\", %s\"command\": \"title %s actionbar \\\"%s just ran\\\"\"}"
			.formatted(world ? "" : "\"as\": \"$this\", ", world ? "@a" : "@a[distance=..16]", name);
		if (on == Triggers.ENTITY_TICK) show = """
			{"type": "if", "condition": {"type": "equals", "a": {"type": "modulo", "a": {"type": "get", "property": "age", "of": "$this"}, "b": 20}, "b": 0}, "then": [
						%s
					]}""".formatted(show);
		if (on == Triggers.ITEM_USE_TICK) show = """
			{"type": "if", "condition": {"type": "equals", "a": "$ticks", "b": 20}, "then": [
						%s
					]}""".formatted(show);
		return """
			{
				"trigger": "%s",%s
				"actions": [
					%s
				]
			}""".formatted(trigger, who.isEmpty() ? "" : "\n\t\"entities\": \"" + who + "\",", show);
	}

	public static String playing(String mob, ResourceLocation animation) {
		return """
			{
				"entities": "%s",
				"priority": 5,
				"can_start": {"type": "exists", "value": "$target"},
				"start": [
					{"type": "play_animation", "of": "$this", "animation": "%s"}
				]
			}""".formatted(mob, animation);
	}

	// false once somebody changed the goal playing() made
	public static boolean untouched(String json, String mob, ResourceLocation animation) {
		JsonElement goal;
		try {
			goal = JsonParser.parseString(json);
		} catch (JsonParseException e) {
			return false;
		}
		return goal.equals(JsonParser.parseString(playing(mob, animation)));
	}

	public static boolean plays(String json, ResourceLocation animation) {
		try {
			return FileUsers.mentions(JsonParser.parseString(json), Set.of(animation.toString()), null, null, JsonNull.INSTANCE);
		} catch (JsonParseException e) {
			return false;
		}
	}

	public static String attack(String item, ResourceLocation animation) {
		return """
			{
				"input": "click",
				"holding": ["%s"],
				"start": [
					{"type": "play_animation", "of": "$this", "animation": "%s"}
				]
			}""".formatted(item, animation);
	}

	private Starters() {
	}
}
