package com.alexander.ucm;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.model.Completion;
import com.alexander.ucm.editor.model.Cursor;
import com.alexander.ucm.editor.model.IdSource;
import com.alexander.ucm.editor.model.Schema;
import com.alexander.ucm.neoforge.client.editor.GuideStep;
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
import java.lang.reflect.Field;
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
	@Test
	void namesBeforeDescriptions() {
		String desc = "How fast it moves to the side. Above zero is its right, below zero its left";
		assertEquals(0, Completion.rank("strafe", "", "strafe", "Strafe"));
		assertEquals(1, Completion.rank("side", desc, "ucm:sideways_speed", "Sideways Speed"));
		assertEquals(2, Completion.rank("speed sideways", desc, "ucm:sideways_speed", "Sideways Speed"));
		assertEquals(3, Completion.rank("left", desc, "ucm:sideways_speed", "Sideways Speed"));
		assertEquals(3, Completion.rank("speed right", desc, "ucm:sideways_speed", "Sideways Speed"));
		assertEquals(4, Completion.rank("speed up", desc, "ucm:sideways_speed", "Sideways Speed"));
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmtest", path);
	}

	static Cursor at(String text) {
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
		assertTrue(actions.containsAll(List.of("call", "command", "spawn", "start_attack")) && !actions.contains("random")
			&& !actions.contains("data"), actions.toString());
		List<String> number = names("events/a",
			"{\"trigger\": \"entity_hurt\", \"actions\": [{\"type\": \"let\", \"name\": \"n\", \"value\": {\"type\": \"add\", \"a\": |}}]}");
		assertTrue(number.contains("call") && number.contains("command"), number.toString());
		assertTrue(number.contains("add") && !number.contains("let") && !number.contains("greater"), number.toString());
		assertTrue(number.contains("$amount") && !number.contains("$this") && !number.contains("$attacker"), number.toString());

		List<String> goal = names("goals/a", """
				{"state": {"hit": "boolean"}, "tick": [{"type": "repeat", "count": 1, "index": "i",
					"do": [{"type": "let", "name": "n", "value": "$|"}]}]}""");
		assertTrue(goal.containsAll(List.of("$target", "$time", "$phase", "$hit", "$i")), goal.toString());
		List<String> then = names("events/a", """
				{"actions": [{"type": "let", "name": "n", "value": {"type": "do_then",
					"do": [{"type": "let", "name": "x", "value": 2}], "then": "$|"}}]}""");
		assertTrue(then.contains("$x"), then.toString());
		assertEquals(List.of("id", "meta"), names("events/a", "{\"actions\": [{\"type\": \"cancel\", |}]}"));
		assertTrue(names("events/a", "{\"actions\": [{\"type\": \"set\", \"property\": \"|\"}]}").contains("health"));
		assertTrue(names("events/a", "{\"actions\": [{\"type\": \"play_sound\", \"source\": \"|\"}]}").contains("hostile"));
	}

	@Test
	void idInputsHaveKinds() {
		Set<String> free = Set.of("ucm:add_modifier.modifier", "ucm:remove_modifier.modifier", "ucm:has_modifier.modifier",
			"ucm:add_item_modifier.modifier", "ucm:remove_item_modifier.modifier", "ucm:item_modifier.modifier");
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
		assertTrue(set.getFirst().equals("set") && set.getLast().equals("reset_combo") && !set.contains("let"), set.toString());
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
	void blockVariablesInValueInputs() {
		String head = "{\"trigger\": \"entity_tick\", \"actions\": [{\"type\": \"let\", \"name\": \"x\", \"value\": ";
		List<String> condition = names("events/a", head + "{\"type\": \"list_filter\", \"list\": [1], \"condition\": \"$|\"}}]}");
		assertTrue(condition.contains("$element"), condition.toString());
		List<String> list = names("events/a", head + "{\"type\": \"list_filter\", \"list\": \"$|\"}}]}");
		assertFalse(list.contains("$element"), list.toString());
		List<String> where = names("events/a", head + "{\"type\": \"nearby\", \"at\": \"$this\", \"radius\": 4, \"where\": {\"type\": \"exists\", \"value\": \"$|\"}}}]}");
		assertTrue(where.contains("$entity"), where.toString());
		List<String> at = names("events/a", head + "{\"type\": \"nearby\", \"at\": \"$|\"}}]}");
		assertFalse(at.contains("$entity"), at.toString());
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
				{"target": "ucmtest:events/target#a", "path": "value", "priority": 1, "replace": 2}"""),
			"goals", List.of("""
				{"entities": "minecraft:zombie", "selector": "goal", "priority": 1, "flags": ["move"], "replaceable": false, "pause_brain": true,
				"cooldown": 1, "state": {"hit": "boolean"}, "can_start": true, "can_continue": true, "start": [], "tick": [], "stop": []}""", """
				{"entities": "minecraft:villager", "selector": "brain", "activity": "minecraft:fight", "priority": 1, "can_start": true,
				"phases": [{"name": "a", "duration": 1, "windup": true, "until": true, "start": [], "tick": []}]}"""),
			"data", List.of("""
				{"type": "number", "default": 1, "save": true, "sync": "self", "keep_on_death": true}"""),
			"tables", List.of("""
				{"keys": "text", "type": "number", "default": 0, "replace": true, "entries": {"slash": 1}}"""),
			"ai", List.of("""
				{"entities": "minecraft:zombie", "remove": ["MeleeAttackGoal"],
					"brain": {"remove": ["MeleeAttack"], "activities": {"minecraft:rest": {"remove": true},
				"ucmtest:charge": {"before": "minecraft:fight", "requires": {"minecraft:attack_target": "present"}},
					"ucmtest:flee": {"after": "minecraft:fight"}}},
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

	private static JsonObject lang() throws IOException {
		try (Reader reader = new InputStreamReader(CompletionTests.class.getResourceAsStream("/assets/ucm/lang/en_us.json"), StandardCharsets.UTF_8)) {
			return JsonParser.parseReader(reader).getAsJsonObject();
		}
	}

	@Test
	void everyTutorialStepHasItsTexts() throws IOException {
		JsonObject lang = lang();
		List<String> missing = new ArrayList<>();
		for (GuideStep step : GuideStep.ALL) {
			List<String> keys = new ArrayList<>(List.of("ucm.tutorial." + step.chapter(), "ucm.tutorial." + step.chapter() + ".about",
				step.lang("title"), step.lang("text")));
			if (!step.isEnd()) keys.add(step.lang("do"));
			if (step.needs().isOutside())
				keys.addAll(List.of(step.lang("toast"), step.lang("toast.other"), step.lang("toast.text"), step.lang("text.window"),
					step.lang("do.window")));
			if (step.link() != null) keys.add(step.link().lang());
			for (String key : keys) {
				if (!lang.has(key)) missing.add(key);
			}
		}
		assertEquals(List.of(), missing);
		assertEquals(GuideStep.CHAPTERS, GuideStep.ALL.stream().filter(GuideStep::isEnd).map(GuideStep::chapter).toList());
	}

	// someone opened each of these links, check a new one before adding it
	@Test
	void everyTutorialLinkIsKnown() {
		Set<String> checked = Set.of("https://easings.net/", "https://minecraft.wiki/w/Data_pack",
			"https://minecraft.wiki/w/Tutorial:Installing_a_data_pack",
			"https://minecraft.wiki/w/Effect", "https://www.blockbench.net/",
			"https://discord.gg/GCN2Hv4Qzr", "https://github.com/AlexandersFunAndGames/UCM/issues");
		for (GuideStep.Link link : GuideStep.Link.values()) {
			// the sound list is a game screen, not a web page
			if (link != GuideStep.Link.SOUNDS) assertTrue(checked.contains(link.address), link.address);
		}
	}

	@Test
	void attackBlocksHaveTheirTexts() throws IOException {
		JsonObject lang = lang();
		for (String block : List.of("start_attack", "stop_attack", "attack_playing")) {
			assertTrue(lang.has("ucm.node.ucm." + block) && lang.has("ucm.node.ucm." + block + ".desc"), block);
		}
	}

	@Test
	void everyFieldHasANameAndAText() throws IOException {
		JsonObject lang = lang();
		List<String> missing = new ArrayList<>();
		for (String folder : List.of("events", "functions", "overrides", "goals", "data", "tables", "tags", "ai", "phases")) {
			List<String> keys = folder.equals("phases") ? names("goals/a", "{\"phases\": [{|}]}")
				: names(folder + (folder.equals("tags") ? "/item/a" : "/a"), "{|}");
			assertFalse(keys.isEmpty(), folder);
			for (String key : keys) {
				for (String entry : List.of("ucm.editor." + folder + "." + key, "ucm.editor.field." + folder + "." + key)) {
					if (!lang.has(entry)) missing.add(entry);
				}
			}
		}
		assertEquals(List.of(), missing);
	}

	@Test
	void everyFxFieldHasANameAndAText() throws Exception {
		JsonObject lang = lang();
		Map<String, String> folders = Map.ofEntries(Map.entry("SOUND", "effects"), Map.entry("PARTICLE", "effects"),
			Map.entry("PHOTON", "effects.photon"), Map.entry("TRAIL", "effects"), Map.entry("HITSTOP", "effects"), Map.entry("FLASH", "effects"),
			Map.entry("CAMERA", "effects"), Map.entry("SCREEN", "effects.screen"), Map.entry("ENTITY", "effects.entity"),
			Map.entry("TEXT", "effects.text"), Map.entry("WORLD", "effects.world"));
		// rows these layers share with the simple ones
		Set<String> shared = Set.of("PHOTON anchor", "SCREEN who", "ENTITY pulse", "ENTITY pulse_depth");
		// picked in the layer's header, not a row
		Set<String> header = Set.of("type", "material", "except_material", "weapon", "except_weapon");
		List<String> missing = new ArrayList<>();
		Class<?> parser = Class.forName("com.alexander.ucm.effect.EffectParser");
		for (Map.Entry<String, String> layer : folders.entrySet()) {
			Field field = parser.getDeclaredField(layer.getKey() + "_KEYS");
			field.setAccessible(true);
			for (Object key : (Set<?>) field.get(null)) {
				if (header.contains(key)) continue;
				String folder = key.equals("time") || shared.contains(layer.getKey() + " " + key) ? "effects" : layer.getValue();
				for (String entry : List.of("ucm.editor." + folder + "." + key, "ucm.editor.field." + folder + "." + key)) {
					if (!lang.has(entry)) missing.add(entry);
				}
			}
		}
		assertEquals(List.of(), missing);
	}

	@Test
	void longStringsDontOverflow() {
		String text = "a".repeat(200000), escapes = "a\\n".repeat(50000);
		assertEquals(text, Cursor.tree("{\"a\": \"" + text + "\"}").string("a"));
		assertEquals(escapes, Cursor.tree("{\"a\": \"" + escapes + "\"}").string("a"));
		Cursor.Tree tree = Cursor.tree("{\"a\\\"b\": \"c\\\\\", \"d\": [\"\\n{,}\", 12], \"e\": \"open\\");
		assertEquals("c\\\\", tree.string("a\\\"b"));
		assertEquals("\\n{,}", ((Cursor.Tree) tree.get("d")).string(0));
		assertEquals("12", ((Cursor.Tree) tree.get("d")).string(1));
		assertEquals("open", tree.string("e"));
	}
}
