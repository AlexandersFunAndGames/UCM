package com.alexander.ucm;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.model.Completion;
import com.alexander.ucm.editor.model.Cursor;
import com.alexander.ucm.editor.model.IdSource;
import com.alexander.ucm.editor.model.Schema;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.Side;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompletionTests {
	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmtest", path);
	}

	private static Cursor at(String text) {
		int caret = text.indexOf('|');
		return Cursor.at(text.substring(0, caret) + text.substring(caret + 1), caret);
	}

	private static Schema schema(String file) {
		return new Schema(id(file), IdSource.COMMON);
	}

	private static List<String> names(String file, String text) {
		return schema(file).complete(at(text)).stream().map(Completion::name).toList();
	}

	private static void assertSpot(String text, boolean inKey, String prefix, Object... path) {
		Cursor cursor = at(text);
		assertEquals(List.of(path), cursor.path(), text);
		assertEquals(inKey, cursor.inKey(), text);
		assertEquals(prefix, cursor.prefix(), text);
	}

	private static void assertReplaces(String text, String replaced) {
		Cursor cursor = at(text);
		assertEquals(replaced, text.replace("|", "").substring(cursor.start(), cursor.end()), text);
	}

	@Test
	void cursor() {
		assertSpot("{\"trig|\": 1}", true, "trig");
		assertSpot("{\"trigger\": \"entity_|\"}", false, "entity_", "trigger");
		assertSpot("{\"actions\": [{\"type\": \"if\", |}]}", true, "", "actions", 0);
		assertSpot("{\"actions\": [{\"type\": \"i|f\"}]}", false, "i", "actions", 0, "type");
		assertSpot("{\"actions\": [{\"type\": \"let\", \"value\": {\"type\": \"add\", \"a\": |}}]}", false, "", "actions", 0, "value", "a");
		assertSpot("{\"actions\": [{\"type\": \"let\", \"value\": \"$at|\"}]}", false, "$at", "actions", 0, "value");
		assertSpot("{\"actions\": [1, |]}", false, "", "actions", 1);
		assertSpot("{\"priority\": 2\n\"actions\": [{\"type\": \"cancel\" \"id\": \"a\"}, {\"ty|", true, "ty", "actions", 1);
		assertSpot("{\"trigger\": \"entity_h|", false, "entity_h", "trigger");
		assertSpot("{\"a\": [[1, \"b|c\"]]}", false, "b", "a", 0, 1);

		assertReplaces("{\"trig|ger\": 1}", "\"trigger\"");
		assertReplaces("{\"a\": \"x\\\"y|z\"}", "\"x\\\"yz\"");
		assertReplaces("{\"a\": [[1, \"b|c\"]]}", "\"bc\"");
		assertReplaces("{\"trigger\": \"entity_h|", "\"entity_h");
		assertReplaces("{\"type\": \"hurt\", \"o|\"amount\": 1}", "\"o");
		assertReplaces("{\"of\": \"|, \"amount\": 1}", "\"");
		assertReplaces("{\"a\": [\"x|, \"y\"]}", "\"x");

		assertEquals(List.of(), names("events/a", "{\"priority\": 1}\n|"));
		assertTrue(names("events/a", "{\"priority\": 1}, |}").contains("actions"));
	}

	@Test
	void schema() {
		assertTrue(names("events/a", "{|}").containsAll(List.of("trigger", "entities", "priority", "key", "actions")));
		assertEquals(List.of("actions", "entities", "priority"), names("events/a", "{\"trigger\": \"entity_hurt\", |}"));

		List<String> actions = names("events/a", "{\"actions\": [{\"type\": \"|\"}]}");
		assertTrue(actions.contains("let") && !actions.contains("add"), actions.toString());
		List<String> number = names("events/a", "{\"trigger\": \"entity_hurt\", \"actions\": [{\"type\": \"let\", \"name\": \"n\", \"value\": {\"type\": \"add\", \"a\": |}}]}");
		assertTrue(number.contains("add") && !number.contains("let") && !number.contains("greater"), number.toString());
		assertTrue(number.contains("$amount") && !number.contains("$this") && !number.contains("$attacker"), number.toString());

		List<String> goal = names("goals/a", "{\"state\": {\"hit\": \"boolean\"}, \"tick\": [{\"type\": \"repeat\", \"count\": 1, \"index\": \"i\", \"do\": [{\"type\": \"let\", \"name\": \"n\", \"value\": \"$|\"}]}]}");
		assertTrue(goal.containsAll(List.of("$target", "$time", "$phase", "$hit", "$i")), goal.toString());
		assertEquals(List.of("id", "meta"), names("events/a", "{\"actions\": [{\"type\": \"cancel\", |}]}"));
		assertTrue(names("events/a", "{\"actions\": [{\"type\": \"set\", \"property\": \"|\"}]}").contains("health"));
		assertTrue(names("events/a", "{\"actions\": [{\"type\": \"play_sound\", \"source\": \"|\"}]}").contains("hostile"));
	}

	@Test
	void idInputsHaveKinds() {
		Set<String> free = Set.of("ucm:add_modifier.modifier", "ucm:remove_modifier.modifier", "ucm:has_modifier.modifier");
		List<String> missing = new ArrayList<>();
		for (NodeType type : ScriptRegistries.NODE_TYPES) {
			for (NodeType.Input input : type.inputs()) {
				String name = ScriptRegistries.NODE_TYPES.getKey(type) + "." + input.name();
				if (input.kind() == NodeType.InputKind.ID && input.ids() == null && !free.contains(name)) missing.add(name);
			}
		}
		assertEquals(List.of(), missing);
	}

	@Test
	void halfTyped() {
		String let = "{\"type\": \"let\", \"name\": \"m\", \"value\": \"$|\"}";
		for (String text : List.of(
			"{\"state\": {\"hit\": }, \"tick\": [" + let + "]}",
			"{\"state\": {\"hit\": {}}, \"tick\": [" + let + "]}",
			"{\"state\": [\"x\"], \"tick\": [" + let + "]}",
			"{\"tick\": [{\"type\": \"let\", \"name\": \"n\", \"value\": {\"type\": \"hurt\"}}, " + let + "]}",
			"{\"tick\": [{\"type\": \"for_each\", \"list\": {\"type\": \"hurt\"}, \"element\": \"e\", \"do\": [" + let + "]}]}")) {
			assertTrue(names("goals/a", text).contains("$target"), text);
			schema("goals/a").describe(at(text));
		}
	}

	@Test
	void filtered() {
		assertEquals(List.of("trigger"), names("events/a", "{\"trig|\"}"));
		List<String> set = names("events/a", "{\"actions\": [{\"type\": \"SET|\"}]}");
		assertTrue(set.getFirst().equals("set") && set.getLast().equals("reset") && !set.contains("let"), set.toString());
		assertEquals(List.of(), names("events/a", "{\"actions\": [{\"type\": \"zzz|\"}]}"));
	}

	@Test
	void variableTypes() {
		String head = "{\"trigger\": \"entity_hurt\", \"actions\": [{\"type\": \"let\", \"name\": \"d\", \"value\": {\"type\": \"random\"}}, ";
		List<String> amount = names("events/a", head + "{\"type\": \"hurt\", \"of\": \"$this\", \"amount\": \"$|\"}]}");
		assertTrue(amount.containsAll(List.of("$d", "$amount")) && !amount.contains("$this"), amount.toString());
		List<String> of = names("events/a", head + "{\"type\": \"hurt\", \"of\": \"$|\"}]}");
		assertTrue(of.contains("$this") && !of.contains("$d") && !of.contains("$amount"), of.toString());

		String loop = "{\"trigger\": \"entity_tick\", \"actions\": [{\"type\": \"for_each\", \"list\": {\"type\": \"nearby\", \"at\": \"$this\", \"radius\": 4}, "
			+ "\"element\": \"e\", \"index\": \"i\", \"do\": [{\"type\": \"hurt\", ";
		List<String> element = names("events/a", loop + "\"of\": \"$|\"}]}]}");
		assertTrue(element.contains("$e") && !element.contains("$i"), element.toString());
		List<String> index = names("events/a", loop + "\"amount\": \"$|\"}]}]}");
		assertTrue(index.contains("$i") && !index.contains("$e"), index.toString());
	}

	@Test
	void schemaKeysLoad() {
		Map<String, List<String>> samples = Map.of(
			"events", List.of("""
				{"trigger": "data_set", "entities": ["minecraft:zombie"], "priority": 1, "key": "mana", "actions": []}"""),
			"functions", List.of("""
				{"params": {"x": "number"}, "returns": "number", "body": [], "result": "$x"}""", """
				{"returns": "number", "value": 1}"""),
			"overrides", List.of("""
				{"target": "ucmtest:events/target#a", "priority": 1, "replace": {"type": "let", "name": "n", "value": 2}}"""),
			"goals", List.of("""
				{"entities": "minecraft:zombie", "selector": "goal", "priority": 1, "flags": ["move"], "interruptible": false, "pause_brain": true,
				"cooldown": 1, "state": {"hit": "boolean"}, "can_start": true, "can_continue": true, "start": [], "tick": [], "stop": []}""", """
				{"entities": "minecraft:villager", "selector": "brain", "activity": "minecraft:fight", "priority": 1, "can_start": true,
				"phases": [{"name": "a", "duration": 1, "windup": true, "until": true, "start": [], "tick": []}]}"""),
			"data", List.of("""
				{"type": "number", "default": 1, "save": true, "sync": "self", "keep_on_death": true}"""),
			"ai", List.of("""
				{"entities": "minecraft:zombie", "remove": ["MeleeAttackGoal"], "brain": {"remove": ["MeleeAttack"], "activities": {"minecraft:rest": {"remove": true},
				"ucmtest:charge": {"before": "minecraft:fight", "requires": {"minecraft:attack_target": "present"}}, "ucmtest:flee": {"after": "minecraft:fight"}}},
				"set_priority": {"ZombieAttackGoal": 3},
				"path_malus": {"water": 8}, "can_open_doors": true, "can_pass_doors": true, "can_float": true}"""));
		samples.forEach((folder, texts) -> {
			Set<String> used = new HashSet<>();
			for (String text : texts) {
				Map<ResourceLocation, JsonElement> files = new HashMap<>();
				files.put(id("data/mana"), JsonParser.parseString("{\"type\": \"number\"}"));
				files.put(id("events/target"), JsonParser.parseString("""
					{"trigger": "entity_tick", "actions": [{"type": "let", "id": "a", "name": "n", "value": 1}]}"""));
				JsonElement json = JsonParser.parseString(text);
				files.put(id(folder + "/sample"), json);
				assertEquals(List.of(), Scripts.load(files, Side.SERVER, null).errors(), text);
				used.addAll(json.getAsJsonObject().keySet());
			}
			Set<String> listed = new HashSet<>(names(folder + "/sample", "{|}"));
			if (folder.equals("goals")) listed.addAll(names("goals/sample", "{\"selector\": \"brain\", |}"));
			assertEquals(used, listed, folder);
		});

		JsonObject phase = JsonParser.parseString(samples.get("goals").getLast()).getAsJsonObject().getAsJsonArray("phases").get(0).getAsJsonObject();
		assertEquals(phase.keySet(), Set.copyOf(names("goals/sample", "{\"phases\": [{|}]}")));
		JsonObject brain = JsonParser.parseString(samples.get("ai").getFirst()).getAsJsonObject().getAsJsonObject("brain");
		assertEquals(brain.keySet(), Set.copyOf(names("ai/sample", "{\"brain\": {|}}")));
		Set<String> activity = new HashSet<>();
		brain.getAsJsonObject("activities").asMap().values().forEach(entry -> activity.addAll(entry.getAsJsonObject().keySet()));
		assertEquals(activity, Set.copyOf(names("ai/sample", "{\"brain\": {\"activities\": {\"minecraft:fight\": {|}}}}")));
	}

	@Test
	void errorLine() {
		String text = "{\n\t\"actions\": [\n\t\t{\"type\": \"cancel\"},\n\t\t{\n\t\t\t\"type\": \"x\",\n\t\t\t\"amount\": 1\n\t\t}\n\t]\n}";
		assertEquals(6, Cursor.line(text, "actions[1].amount"));
		assertEquals(6, Cursor.line(text, ".actions[1].amount"));
		assertEquals(4, Cursor.line(text, "actions[1].gone"));
	}

	@Test
	void everyFieldHasANameAndAText() throws IOException {
		JsonObject lang;
		try (Reader reader = new InputStreamReader(CompletionTests.class.getResourceAsStream("/assets/ucm/lang/en_us.json"), StandardCharsets.UTF_8)) {
			lang = JsonParser.parseReader(reader).getAsJsonObject();
		}
		List<String> missing = new ArrayList<>();
		for (String folder : List.of("events", "functions", "overrides", "goals", "data", "ai", "phases")) {
			List<String> keys = folder.equals("phases") ? names("goals/a", "{\"phases\": [{|}]}") : names(folder + "/a", "{|}");
			assertFalse(keys.isEmpty(), folder);
			for (String key : keys) {
				for (String entry : List.of("ucm.editor." + folder + "." + key, "ucm.editor.field." + folder + "." + key)) {
					if (!lang.has(entry)) missing.add(entry);
				}
			}
		}
		assertEquals(List.of(), missing);
	}
}
