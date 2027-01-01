package com.alexander.ucm;

import com.alexander.ucm.Constants;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.editor.model.Block;
import com.alexander.ucm.editor.model.Completion;
import com.alexander.ucm.editor.model.Cursor;
import com.alexander.ucm.editor.model.IdSource;
import com.alexander.ucm.editor.model.Schema;
import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.editor.model.Slot;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.store.DataTypes;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EditorModelTests {
	private static final String EVENT = """
		{"trigger": "entity_tick", "entities": ["minecraft:zombie"], "priority": 2, "actions": [
			{"type": "let", "id": "start", "name": "total", "value": 0, "meta": {"comment": "hello", "x": 4}},
			{"type": "if", "condition": {"type": "greater", "a": "$total", "b": 1}, "then": [
				{"type": "set_var", "name": "total", "value": {"type": "add", "a": "$total", "b": 2}},
				{"type": "if", "condition": true, "then": [], "else": [{"type": "set_var", "name": "total", "value": 3}]},
				{"type": "set_var", "name": "total", "value": {"type": "multiply", "a": "$total", "b": 3}}
			]}
		]}""";
	private static final String FUNCTION = """
		{"params": {"x": "number", "y": "number"}, "returns": "number", "body": [
			{"type": "let", "name": "sum", "value": {"type": "add", "a": "$x", "b": "$y"}}
		], "result": "$sum"}""";
	private static final String OVERRIDE = """
		{"target": "ucmtest:events/a", "id": "start", "replace": {"type": "let", "name": "total", "value": 10}}""";

	private static final Path RESOURCES = Path.of(System.getProperty("ucm.testData"));

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmtest", path);
	}

	private static ScriptFile decode(String path, String json) {
		return ScriptFile.decode(id(path), JsonParser.parseString(json));
	}

	private static void assertRoundTrip(String path, String json) {
		JsonElement expected = JsonParser.parseString(json);
		JsonElement actual = decode(path, json).encode();
		assertEquals(expected, actual, path + " round trip");
		assertEquals(expected.toString(), actual.toString(), path + " key order");
	}

	@Test
	void roundTrips() {
		assertRoundTrip("events/a", EVENT);
		assertRoundTrip("functions/f", FUNCTION);
		assertRoundTrip("overrides/a/start", OVERRIDE);
		assertRoundTrip("data/mana", """
			{"type": "number", "default": 20, "sync": "owner"}""");
		assertRoundTrip("events/call", """
			{"trigger": "entity_tick", "actions": [
				{"type": "let", "name": "r", "value": {"type": "call", "function": "ucmtest:f", "args": {"x": 1, "y": {"type": "add", "a": "$a", "b": 2}}}}
			]}""");
	}

	private static Slot value(String json) {
		return decode("events/v", "{\"actions\": [{\"type\": \"set\", \"value\": " + json + "}]}").get("actions[0].value");
	}

	private static Block created(String file, String json, String type) {
		List<Completion> vars = new Schema(id(file), IdSource.COMMON).variables(json);
		return Block.create(ResourceLocation.fromNamespaceAndPath("ucm", type),
			name -> vars.stream().filter(v -> v.name().equals("$" + name)).map(v -> ValueType.parse(v.type())).findFirst().orElse(null));
	}

	@Test
	void newBlocksFillInTheirWorld() {
		String event = "{\"trigger\": \"entity_tick\", \"actions\": []}";
		for (String type : List.of("spawn", "play_sound")) {
			assertEquals(new Slot.Var("level"), created("events/a", event, type).inputs().get("level"));
			assertEquals(new Slot.Var("level"), created("goals/a", "{\"start\": []}", type).inputs().get("level"));
			assertNull(created("functions/f", "{\"body\": []}", type).inputs().get("level"));
		}
		assertEquals(new Slot.Var("this"), created("events/a", event, "swing").inputs().get("of"));
		assertNull(created("functions/f", "{\"body\": []}", "swing").inputs().get("of"));
		assertNull(created("functions/f", "{\"params\": {\"level\": \"number\"}, \"body\": []}", "spawn").inputs().get("level"));
	}

	private static ValueType living(String name) {
		return name.equals("this") ? ValueType.LIVING : null;
	}

	private static String around(String type, String old) {
		Block block = Block.around(Block.create(ResourceLocation.fromNamespaceAndPath("ucm", type)), value(old),
			name -> name.equals("dir") ? ValueType.VEC3 : name.equals("target") ? ValueType.LIVING : ValueType.ANY);
		return block == null ? null : block.encode().toString();
	}

	@Test
	void newBlocksTakeInWhatWasThere() {
		assertEquals("""
			{"type":"vec_scale","vec":{"type":"vec_add","a":"$x","b":"$y"}}""", around("multiply", """
			{"type": "vec_add", "a": "$x", "b": "$y"}"""), "a vector turns multiply into scale");
		assertEquals("""
			{"type":"vec_scale","vec":{"type":"get","property":"motion","of":"$this"}}""", around("multiply", """
			{"type": "get", "property": "motion", "of": "$this"}"""), "a property counts as what it gives");
		assertEquals("""
			{"type":"multiply","a":{"type":"get","property":"health","of":"$this"}}""", around("multiply", """
			{"type": "get", "property": "health", "of": "$this"}"""));
		assertEquals("""
			{"type":"and","a":{"type":"get","property":"on_ground","of":"$this"}}""", around("and", """
			{"type": "get", "property": "on_ground", "of": "$this"}"""));
		assertEquals("""
			{"type":"multiply","a":"$amount"}""", around("multiply", "\"$amount\""));
		assertEquals("""
			{"type":"vec_scale","vec":"$dir"}""", around("multiply", "\"$dir\""));
		assertEquals("""
			{"type":"select","then":"$target"}""", around("select", "\"$target\""), "an entity is no condition");
		assertNull(around("if", """
			{"type": "cancel"}"""), "an action is no value");
		assertNull(around("less", """
			{"type": "get", "property": "on_ground", "of": "$this"}"""), "true or false doesn't fit a number");
		assertNull(around("vec3", """
			{"type": "random"}"""), "x, y and z are filled in already");
	}

	@Test
	void triggerDropsWhatItDoesNotTake() {
		ScriptFile file = decode("events/a", """
			{"trigger": "data_set", "entities": ["minecraft:zombie"], "key": "ucmtest:mana", "actions": []}""");
		file.setTrigger("entity_hurt");
		assertEquals(List.of("trigger", "entities"), List.copyOf(file.header().keySet()));
		file.setTrigger("world_data_set");
		assertEquals(List.of("trigger"), List.copyOf(file.header().keySet()));
	}

	@Test
	void keepsWhatItCannotMap() {
		String json = """
			{"trigger": "entity_tick", "actions": [
				{"type": "mod:weird", "x": [1, {"y": null}]},
				{"type": "let", "name": "n", "value": 1, "bogus": 5},
				{"type": "let", "name": 5, "value": null},
				{"type": "let", "id": 7, "name": "n", "value": 1},
				"stray",
				{"type": "let", "name": "$n", "value": "$Bad name"}
			]}""";
		assertRoundTrip("events/odd", json);
		ScriptFile file = decode("events/odd", json);
		for (int i : new int[]{0, 1, 3}) {
			assertInstanceOf(Slot.Raw.class, file.get("actions[" + i + "]"), "actions[" + i + "]");
		}
		assertInstanceOf(Block.class, file.get("actions[2]"));
		assertInstanceOf(Slot.Raw.class, file.get("actions[2].name"));
		assertInstanceOf(Slot.Literal.class, file.get("actions[4]"));
		assertInstanceOf(Slot.Raw.class, file.get("actions[5].name"));
		assertInstanceOf(Slot.Raw.class, file.get("actions[5].value"));
		assertRoundTrip("events/notobject", "[1, 2]");
		assertRoundTrip("events/notarray", """
			{"trigger": "entity_tick", "actions": 5}""");
	}

	@Test
	void nullsSurviveAnEdit() {
		ScriptFile file = decode("ai/doors", """
			{"entities": "minecraft:zombie", "note": null, "brain": {"note": null}}""");
		file.setHeader("can_float", new JsonPrimitive(true));
		assertEquals(file.encode(), JsonParser.parseString(EditorFiles.pretty(file.encode())));
	}

	@Test
	void onlyObjectsHaveBlocks() {
		assertTrue(decode("data/mana", "{}").hasBlocks());
		assertFalse(decode("data/mana", "[]").hasBlocks());
		assertFalse(decode("events/a", "").hasBlocks());
		assertFalse(decode("moves/swing", "{}").hasBlocks());
	}

	@Test
	void literalsAndVars() {
		String json = """
			{"trigger": "entity_tick", "actions": [{"type": "let", "name": "t", "value": {"type": "add", "a": "$$5", "b": "$x"}}]}""";
		assertRoundTrip("events/dollar", json);
		ScriptFile file = decode("events/dollar", json);
		assertEquals(new Slot.Literal(new JsonPrimitive("$5")), file.get("actions[0].value.a"));
		assertEquals(new Slot.Var("x"), file.get("actions[0].value.b"));
		assertEquals(new Slot.Literal(new JsonPrimitive("t")), file.get("actions[0].name"));
	}

	@Test
	void kindsAndHeader() {
		assertEquals(ScriptFile.Kind.EVENT, decode("events/a", EVENT).kind());
		assertEquals(ScriptFile.Kind.FUNCTION, decode("functions/f", FUNCTION).kind());
		assertEquals(ScriptFile.Kind.OVERRIDE, decode("overrides/a/start", OVERRIDE).kind());
		assertEquals(ScriptFile.Kind.DATA, decode("data/mana", "{}").kind());
		assertEquals(List.of("trigger", "entities", "priority"), List.copyOf(decode("events/a", EVENT).header().keySet()));
		assertEquals(List.of("target", "id"), List.copyOf(decode("overrides/a/start", OVERRIDE).header().keySet()));
		assertEquals(List.of("body", "result"), List.copyOf(decode("functions/f", FUNCTION).roots().keySet()));
		assertTrue(decode("data/mana", "{\"type\": \"number\"}").roots().isEmpty());
	}

	@Test
	void valueTakenOutKeepsItsSpot() {
		ScriptFile query = decode("queries/charge", "{\"value\": 0}");
		query.clear("value");
		assertTrue(query.spots().containsKey("value"));
		assertEquals(List.of("value"), List.copyOf(decode("queries/charge", "{}").spots().keySet()));
		assertEquals(List.of("actions"), List.copyOf(decode("events/a", "{}").spots().keySet()));
		assertEquals(List.of("body", "result"), List.copyOf(decode("functions/f", "{}").spots().keySet()));
		assertEquals(List.of("body", "result"), List.copyOf(decode("functions/f", "{\"result\": 1}").spots().keySet()));
		assertEquals(List.of("value"), List.copyOf(decode("functions/f", "{\"value\": 1}").spots().keySet()));
		assertEquals(List.of("replace"), List.copyOf(decode("overrides/a/start", "{}").spots().keySet()));
	}

	@Test
	void metaAndIds() {
		Block block = (Block) decode("events/a", EVENT).get("actions[0]");
		assertEquals("start", block.id());
		assertEquals(JsonParser.parseString("{\"comment\": \"hello\", \"x\": 4}"), block.meta());
		assertEquals("let", block.type());
	}

	@Test
	void historyOnlyFitsTheFileItWasMadeOn() {
		ScriptFile file = decode("events/a", EVENT);
		file.set("actions[1].then[0].value.b", new Slot.Literal(new JsonPrimitive(7)));
		String saved = EVENT.replace("\"b\": 2}", "\"b\": 7}");
		assertTrue(file.holds(JsonParser.parseString(saved)));
		assertFalse(file.holds(JsonParser.parseString(EVENT.replace("\"b\": 2}", "\"b\": 9}"))));
		file.undo();
		assertEquals(JsonParser.parseString(EVENT), file.encode());
	}

	@Test
	void typingIsOneUndoStep() {
		ScriptFile file = decode("events/a", EVENT);
		file.set("actions[1].then[0].value.b", new Slot.Literal(new JsonPrimitive(7)));
		JsonElement edited = file.encode().deepCopy();
		file.retype(JsonParser.parseString("{\"trigger\": \"entity_tic\"}"));
		file.retype(JsonParser.parseString("{\"trigger\": \"entity_tick\"}"));
		file.undo();
		assertEquals(edited, file.encode());
		file.undo();
		assertEquals(JsonParser.parseString(EVENT), file.encode());
	}

	@Test
	void editLiteral() {
		ScriptFile file = decode("events/a", EVENT);
		file.set("actions[1].then[0].value.b", new Slot.Literal(new JsonPrimitive(7)));
		JsonElement expected = JsonParser.parseString(EVENT.replace("\"b\": 2}", "\"b\": 7}"));
		assertEquals(expected, file.encode());
		file.undo();
		assertEquals(JsonParser.parseString(EVENT), file.encode());
		file.redo();
		assertEquals(expected, file.encode());
	}

	@Test
	void insertPaletteBlock() {
		ScriptFile file = decode("events/a", EVENT);
		assertTrue(Block.palette(ScriptFile.Kind.EVENT).get("flow").contains(ResourceLocation.fromNamespaceAndPath("ucm", "repeat")));
		Block repeat = Block.create(ResourceLocation.fromNamespaceAndPath("ucm", "repeat"));
		file.insert("actions[1].then", 1, repeat);
		assertEquals(JsonParser.parseString("{\"type\": \"repeat\", \"do\": []}"), file.get("actions[1].then[1]").encode());
		assertEquals(4, ((Slot.ListOf) file.get("actions[1].then")).items().size());
		file.move("actions[1].then", 1, 3);
		assertEquals(repeat, file.get("actions[1].then[3]"));
		file.remove("actions[1].then", 3);
		assertEquals(JsonParser.parseString(EVENT), file.encode());

		Block vec = Block.create(ResourceLocation.fromNamespaceAndPath("ucm", "vec3"));
		assertEquals(JsonParser.parseString("{\"type\": \"vec3\", \"x\": 0, \"y\": 0, \"z\": 0}"), vec.encode());
		Block add = Block.create(ResourceLocation.fromNamespaceAndPath("ucm", "add"));
		assertEquals(JsonParser.parseString("{\"type\": \"add\"}"), add.encode());
		Block swing = Block.create(ResourceLocation.fromNamespaceAndPath("ucm", "swing"), EditorModelTests::living);
		assertEquals(JsonParser.parseString("{\"type\": \"swing\", \"of\": \"$this\"}"), swing.encode());
		Block get = Block.create(ResourceLocation.fromNamespaceAndPath("ucm", "get"), EditorModelTests::living);
		assertEquals(new Slot.Var("this"), get.inputs().get("of"));
	}

	@Test
	void clearAndUndoCap() {
		ScriptFile file = decode("events/a", EVENT);
		Block first = (Block) file.get("actions[0]");
		file.edit(() -> first.setMeta(null));
		file.clear("actions[1].then[0].value");
		assertInstanceOf(Block.class, file.get("actions[1].then[0].value"));
		assertFalse(file.encode().toString().contains("meta"));
		for (int i = 0; i < 150; i++) file.setHeader("priority", new JsonPrimitive(i));
		int undone = 0;
		while (file.canUndo()) {
			file.undo();
			undone++;
		}
		assertEquals(100, undone);
	}

	@Test
	void pasteAfterAListItem() {
		ScriptFile file = decode("events/a", EVENT);
		Block copied = Block.parse(file.get("actions[1].then[0]").encode().toString());
		assertTrue(file.paste("actions[1].then[0]", copied));
		assertEquals(file.get("actions[1].then[0]").encode(), file.get("actions[1].then[1]").encode());
		file.undo();
		assertEquals(JsonParser.parseString(EVENT), file.encode());
	}

	@Test
	void variablesAtABlock() {
		String json = """
			{"trigger": "entity_tick", "actions": [
				{"type": "let", "name": "before", "value": 1},
				{"type": "for_each", "list": [1, 2], "element": "item", "do": [{"type": "command", "command": "a"}]},
				{"type": "command", "command": "b"},
				{"type": "let", "name": "after", "value": 2}
			]}""";
		Schema schema = new Schema(id("events/a"), IdSource.COMMON);
		List<String> after = schema.variables(json, "actions[2].command").stream().map(Completion::name).toList();
		assertTrue(after.contains("$this") && after.contains("$before"), after.toString());
		assertFalse(after.contains("$after") || after.contains("$item"), after.toString());
		assertTrue(schema.variables(json, "actions[1].do[0].command").stream().anyMatch(var -> var.name().equals("$item")));
	}

	@Test
	void pasteIntoAnEmptyList() {
		ScriptFile file = decode("events/a", EVENT);
		assertTrue(file.paste("actions[1].then[1].then", Block.parse(file.get("actions[0]").encode().toString())));
		String copy = file.get("actions[0]").encode().toString().replace("\"start\"", "\"start_2\"");
		assertEquals(JsonParser.parseString(copy), file.get("actions[1].then[1].then[0]").encode());
	}

	@Test
	void pasteRefusesWhatDoesNotFit() {
		ScriptFile file = decode("events/a", EVENT);
		Block action = Block.parse(file.get("actions[0]").encode().toString());
		assertFalse(file.paste("actions[1].condition", action));
		assertFalse(file.paste("actions[1].then[0]", Block.parse("{\"type\": \"add\", \"a\": 1, \"b\": 2}")));
		assertEquals(JsonParser.parseString(EVENT), file.encode());
		assertFalse(file.canUndo());
	}

	@Test
	void pasteRefusesTextThatIsNoBlock() {
		for (String text : List.of("", "hello there", "{\"type\": ", "[1, 2]", "{\"type\": \"ucm:nothing\"}",
			"{\"a\": 1}")) assertNull(Block.parse(text), text);
	}

	@Test
	void pasteRefusesTextNestedTooDeep() {
		assertNull(Block.parse("{\"type\": \"add\", \"a\": " + "[".repeat(100_000) + "]".repeat(100_000) + "}"));
	}

	@Test
	void findByErrorPath() {
		ScriptFile file = decode("events/a", EVENT);
		assertInstanceOf(Slot.Literal.class, file.get("actions[1].then[1].else[0].value"));
		assertEquals(new Slot.Var("total"), file.get("actions[1].condition.a"));
		assertInstanceOf(Block.class, file.get("actions[1].then[2]"));
		assertInstanceOf(Slot.ListOf.class, file.get("actions[1].then[9]"));
		assertInstanceOf(Block.class, file.get("actions[1].nope"));
		assertNull(file.get("nope[0]"));
	}

	@Test
	void categories() {
		var palette = Block.palette(ScriptFile.Kind.EVENT);
		assertTrue(palette.get("math").contains(ResourceLocation.fromNamespaceAndPath("ucm", "add")));
		assertTrue(palette.get("logic").contains(ResourceLocation.fromNamespaceAndPath("ucm", "greater")));
		assertTrue(palette.get("effects").contains(ResourceLocation.fromNamespaceAndPath("ucm", "particle")));
	}

	@Test
	void errorPathsStopAtTheBlock() {
		ScriptFile file = decode("events/bad", """
			{"trigger": "entity_tick", "actions": [
				{"type": "mod:weird", "x": 1},
				{"type": "let", "name": "n", "value": 1, "id": "a"},
				{"type": "let", "name": "n", "value": 1, "id": "a"}
			]}""");
		assertInstanceOf(Slot.Raw.class, file.get("actions[0].type"));
		assertInstanceOf(Slot.Raw.class, file.get("actions[0].helth"));
		assertInstanceOf(Block.class, file.get("actions[1]"));
		assertSame(file.get("actions[2]"), file.get("actions[2].id"));
	}

	@Test
	void undoSurvivesInPlaceMeta() {
		ScriptFile file = decode("events/a", EVENT);
		Block block = (Block) file.get("actions[0]");
		file.edit(() -> block.meta().addProperty("comment", "changed"));
		assertEquals("changed", block.meta().get("comment").getAsString());
		file.undo();
		assertEquals(JsonParser.parseString(EVENT), file.encode());
		file.redo();
		assertEquals("changed", ((Block) file.get("actions[0]")).meta().get("comment").getAsString());
	}

	@Test
	void goalAndAiFiles() throws IOException {
		String lunge = Files.readString(RESOURCES.resolve("goals/husk_lunge.json"));
		assertRoundTrip("goals/husk_lunge", lunge);
		assertRoundTrip("ai/zombie_doors", Files.readString(RESOURCES.resolve("ai/zombie_doors.json")));
		assertEquals(ScriptFile.Kind.AI, decode("ai/zombie_doors", "{}").kind());
		assertRoundTrip("ai/piglin", """
			{"entities": "minecraft:piglin", "brain": {"remove": ["MeleeAttack"], "activities": {
				"minecraft:admire_item": {"remove": true},
				"avoid": {"before": "minecraft:fight"},
				"example:berserk": {"after": "minecraft:admire_item", "requires": {"minecraft:attack_target": "present"}}
			}}}""");

		String berserk = """
			{"entities": "minecraft:piglin", "selector": "brain", "activity": "example:berserk", "priority": 0, "cooldown": 1,
				"can_start": true, "tick": [{"type": "swing", "of": "$this"}]}""";
		assertRoundTrip("goals/berserk", berserk);
		assertEquals(List.of("entities", "selector", "activity", "priority"), List.copyOf(decode("goals/berserk", berserk).header().keySet()));

		ScriptFile file = decode("goals/husk_lunge", lunge);
		assertEquals(ScriptFile.Kind.GOAL, file.kind());
		assertEquals(List.of("entities", "priority", "flags", "state"), List.copyOf(file.header().keySet()));
		assertEquals(List.of("cooldown", "can_start", "phases"), List.copyOf(file.roots().keySet()));
		assertEquals("and", ((Block) file.get("can_start")).type());
		assertEquals("melee_attack", ((Block) file.get("phases[1].tick[0].then[0]")).type());
		assertInstanceOf(Block.class, file.get("phases[1].tick[0]"));
		assertInstanceOf(Block.class, file.get("phases[1].until"));
		assertInstanceOf(Slot.Raw.class, file.get("phases[1].duration"));
		assertEquals("leap", ((Slot.Raw) file.get("phases[1].name")).json().getAsString());
	}

	@Test
	void newTableTypeConvertsEntries() {
		String json = """
			{"keys": "entity", "type": "string", "entries": {"minecraft:zombie": "2", "minecraft:pig": "fast"}}""";
		ScriptFile file = decode("tables/speed", json);
		file.setType("number", ValueType.NUMBER);
		assertEquals(JsonParser.parseString("""
			{"keys": "entity", "type": "number", "entries": {"minecraft:zombie": 2, "minecraft:pig": 0}}"""), file.encode());
		file.setType("string", ValueType.STRING);
		assertEquals(JsonParser.parseString("""
			{"keys": "entity", "type": "string", "entries": {"minecraft:zombie": "2", "minecraft:pig": "0"}}"""), file.encode());
		file.undo();
		file.undo();
		assertEquals(JsonParser.parseString(json), file.encode());
	}

	@Test
	void goalVariablesCantUseBuiltInNames() {
		for (String name : List.of("this", "level", "target", "time", "phase", "interrupted")) assertTrue(ScriptFile.takenByGoal(name), name);
		assertFalse(ScriptFile.takenByGoal("hit"));
	}

	@Test
	void phasesKeepUnknownKeys() {
		String json = """
			{"entities": "minecraft:zombie", "priority": 1, "can_start": true, "phases": [
				{"name": "a", "extra": {"x": [1, 2]}, "tick": []},
				"stray",
				{"name": "b", "start": [{"type": "swing", "of": "$this"}]}
			]}""";
		assertRoundTrip("goals/odd", json);
		ScriptFile file = decode("goals/odd", json);
		assertInstanceOf(Slot.Raw.class, file.get("phases[0].extra"));
		assertInstanceOf(Slot.Raw.class, file.get("phases[1]"));
		file.insert("phases[2].start", 1, Block.create(ResourceLocation.fromNamespaceAndPath("ucm", "swing"), EditorModelTests::living));
		file.move("phases", 2, 0);
		assertEquals("b", ((Slot.Raw) file.get("phases[0].name")).json().getAsString());
		file.undo();
		file.undo();
		assertEquals(JsonParser.parseString(json), file.encode());
		assertRoundTrip("goals/notlist", "{\"can_start\": true, \"phases\": 5}");

		String one = """
			{"phases": [{"name": "a", "duration": 1, "start": {"type": "swing", "of": "$this"}, "tick": {"type": "swong"}}, {"name": "b"}]}""";
		assertRoundTrip("goals/one", one);
		ScriptFile single = decode("goals/one", one);
		assertInstanceOf(Block.class, single.find("phases[0].start[0]"));
		assertInstanceOf(Slot.Raw.class, single.find("phases[0].tick[0]"));
		assertEquals("phases[0].tick[0].type", single.path("phases[0].tick.type"));
		assertEquals("phases[0].tick.type", single.loaded("phases[0].tick[0].type"));
		assertEquals("phases[0].duration", single.loaded("phases[0].duration"));
		single.move("phases", 0, 1);
		assertEquals(JsonParser.parseString(one).getAsJsonObject().getAsJsonArray("phases").get(0), single.find("phases[1]").encode());
		single.insert("phases[1].tick", 0, Block.create(ResourceLocation.fromNamespaceAndPath("ucm", "swing"), EditorModelTests::living));
		assertEquals(2, single.find("phases[1].tick").encode().getAsJsonArray().size());
		single.undo();
		single.undo();
		assertEquals(JsonParser.parseString(one), single.encode());
	}

	@Test
	void phaseEdits() {
		String json = """
			{"entities": "minecraft:zombie", "priority": 1, "can_start": true, "start": [{"type": "swing", "of": "$this"}], "tick": [], "stop": []}""";
		ScriptFile file = decode("goals/edit", json);
		file.addPhase("windup");
		assertEquals(JsonParser.parseString("""
			{"entities": "minecraft:zombie", "priority": 1, "can_start": true, "stop": [],
				"phases": [{"name": "windup", "start": [{"type": "swing", "of": "$this"}], "tick": []}]}"""), file.encode());
		assertInstanceOf(Block.class, file.get("phases[0].start[0]"));

		file.addPhase("leap");
		assertEquals(1, file.get("phases[0].duration").encode().getAsInt());
		file.set("phases[1].duration", new Slot.Raw(new JsonPrimitive(0.5)));
		file.move("phases", 1, 0);
		assertEquals("leap", ((Slot.Raw) file.get("phases[0].name")).json().getAsString());
		assertEquals(0.5, file.get("phases[0].duration").encode().getAsDouble());
		file.remove("phases", 1);
		assertEquals(1, ((Slot.ListOf) file.get("phases")).items().size());
		file.clear("phases");
		assertNull(file.get("phases"));

		for (int i = 0; i < 6; i++) file.undo();
		assertEquals(JsonParser.parseString(json), file.encode());
		file.redo();
		assertEquals(List.of("can_start", "stop", "phases"), List.copyOf(file.roots().keySet()));
	}

	@Test
	void windupTogglesOnAGoalPhase() {
		String goal = """
			{"entities": "minecraft:pig", "priority": 0, "can_start": true,
				"phases": [{"name": "wind", "duration": 1}, {"name": "strike", "duration": 1}]}""";
		ScriptFile file = decode("goals/bite", goal);
		file.set("phases[0].windup", new Slot.Raw(new JsonPrimitive(true)));
		JsonElement on = file.encode();
		assertEquals(JsonParser.parseString(goal.replace("\"wind\", \"duration\": 1", "\"wind\", \"duration\": 1, \"windup\": true")), on);
		Scripts marked = Scripts.load(Map.of(id("goals/bite"), on), Side.SERVER, null);
		assertTrue(marked.errors().isEmpty(), marked.errors().toString());
		assertTrue(marked.goals().getFirst().phases().getFirst().windup());
		file.set("phases[0].windup", null);
		assertEquals(JsonParser.parseString(goal), file.encode());
	}

	@Test
	void attackFiles() {
		String json = """
			{"input": "click", "note": {"by": "me"}, "holding": ["minecraft:stick",
				{"item": "minecraft:paper", "components": {"minecraft:custom_model_data": 7}}],
				"after": {"attack": "ucmtest:slash", "window": "parry"}, "can_start": {"type": "greater", "a": "$held", "b": 5},
				"start": [{"type": "play_animation", "of": "$this", "animation": "ucmtest:slash"}]}""";
		assertRoundTrip("attacks/slash", json);
		ScriptFile file = decode("attacks/slash", json);
		assertTrue(file.hasBlocks());
		assertEquals(List.of("input", "note", "holding", "after"), List.copyOf(file.header().keySet()));
		assertEquals(List.of("can_start", "start"), List.copyOf(file.roots().keySet()));

		file.setHeader("input", new JsonPrimitive("hold"));
		file.set("can_start.b", new Slot.Literal(new JsonPrimitive(9)));
		file.insert("start", 1, Block.create(ResourceLocation.fromNamespaceAndPath("ucm", "swing"), EditorModelTests::living));
		assertEquals(JsonParser.parseString(json.replace("click", "hold").replace("\"b\": 5", "\"b\": 9").replace("slash\"}]}",
			"slash\"}, {\"type\": \"swing\", \"of\": \"$this\"}]}")), file.encode());

		for (String id : List.of("attacks/slash", "goals/slash")) {
			String one = "{\"start\": {\"type\": \"swing\", \"of\": \"$this\"}, \"priority\": 1}";
			ScriptFile single = decode(id, one);
			single.setHeader("priority", new JsonPrimitive(2));
			assertEquals(JsonParser.parseString(one.replace("1", "2")), single.encode());
			single.insert("start", 1, Block.create(ResourceLocation.fromNamespaceAndPath("ucm", "swing"), EditorModelTests::living));
			assertEquals(2, single.encode().getAsJsonObject().getAsJsonArray("start").size());
			single.undo();
			single.set("start[0].of", new Slot.Var("target"));
			assertEquals(JsonParser.parseString("{\"start\": [{\"type\": \"swing\", \"of\": \"$target\"}], \"priority\": 2}"), single.encode());
		}

		String typo = "{\"start\": {\"type\": \"play_animation\", \"of\": \"$this\", \"animaton\": \"ucmtest:slash\"}}";
		assertRoundTrip("attacks/slash", typo);
		ScriptFile unread = decode("attacks/slash", typo);
		assertInstanceOf(Slot.Raw.class, unread.find("start[0]"));
		assertEquals("start[0].animaton", unread.path("start.animaton"));
		unread.insert("start", 1, Block.create(ResourceLocation.fromNamespaceAndPath("ucm", "swing"), EditorModelTests::living));
		assertEquals(2, unread.encode().getAsJsonObject().getAsJsonArray("start").size());
		unread.undo();
		assertEquals(JsonParser.parseString(typo), unread.encode());
	}

	private static List<String> offered(String text) {
		int caret = text.indexOf('|');
		return new Schema(id("attacks/slash"), IdSource.COMMON).complete(Cursor.at(text.replace("|", ""), caret)).stream().map(Completion::name).toList();
	}

	@Test
	void attackSchema() {
		assertEquals(Set.of("name", "description", "input", "holding", "offhand", "after", "can_start", "vanilla_attack", "charging", "priority", "cooldown", "start"), Set.copyOf(offered("{|}")));
		assertEquals(List.of("click", "hold", "release", "use", "key_1", "key_2", "key_3", "key_4", "hit", "land"), offered("{\"input\": \"|\"}"));

		List<String> check = offered("{\"can_start\": |}"), inside = offered("{\"can_start\": {\"type\": \"and\", \"a\": |}}");
		for (List<String> names : List.of(check, inside)) {
			assertTrue(names.contains("greater"), names.toString());
			assertFalse(names.contains("has_data") || names.contains("call"), names.toString());
		}
		Schema schema = new Schema(id("attacks/slash"), IdSource.COMMON);
		String placed = "{\"can_start\": {\"type\": \"and\", \"a\": {\"type\": \"has_data\"}}}";
		assertEquals("has_data", schema.describe(Cursor.at(placed, placed.indexOf("has_data") + 2)).name());
		NodeType stored = ScriptRegistries.NODE_TYPES.get(Constants.id("has_data")), call = ScriptRegistries.NODE_TYPES.get(Constants.id("call"));
		for (String path : List.of("can_start", "can_start.a.value")) assertFalse(schema.allows(path, stored) || schema.allows(path, call), path);
		assertTrue(schema.allows("can_start.b", ScriptRegistries.NODE_TYPES.get(Constants.id("greater"))));
		assertTrue(schema.allows("start[0].condition", stored) && schema.allows("start[0]", call));
		Slot any = Slot.decode(JsonParser.parseString("""
			{"type": "not", "value": {"type": "equals", "a": [1, {"type": "has_data"}], "b": 1}}"""),
			NodeType.InputKind.VALUE);
		assertEquals(stored, schema.refused("can_start.a", any).nodeType());
		assertNull(schema.refused("start[0].condition", any));
		assertTrue(new Schema(id("goals/a"), IdSource.COMMON).allows("can_start", stored), "a goal's check only runs on the server");
		assertTrue(offered("{\"can_start\": {\"type\": \"greater\", \"a\": |}}").contains("$held"));

		assertTrue(offered("{\"start\": [{\"type\": \"|\"}]}").contains("call"));
		assertTrue(offered("{\"start\": [{\"type\": \"if\", \"condition\": |}]}").contains("has_data"));
		List<String> amount = offered("{\"start\": [{\"type\": \"let\", \"name\": \"n\", \"value\": |}]}");
		assertTrue(amount.containsAll(List.of("$this", "$level", "$held")), amount.toString());
		assertEquals(List.of("$this", "$level", "$held"), schema.variables("{}").stream().map(Completion::name).toList());
	}

	private static List<String> variables(Rows rows, Rows.Kind kind) {
		return new Schema(id("rows/animations/slam"), IdSource.COMMON, rows.variables(new Rows.Spot(kind, "0"))).variables("{}").stream()
			.map(var -> var.name() + " " + var.type()).toList();
	}

	@Test
	void rowActions() {
		String json = "{\"actions\": [{\"type\": \"attack\", \"attacker\": \"$this\", \"target\": \"$boss\"}]}";
		assertRoundTrip("rows/animations/slam", json);
		ScriptFile file = decode("rows/animations/slam", json);
		assertTrue(file.hasBlocks() && file.header().isEmpty());
		assertInstanceOf(Block.class, file.find("actions[0]"));
		assertFalse(EditorFiles.isScript(id("rows/animations/slam")));

		Rows rows = new Rows(id("animations/slam"), "animation.slam", JsonParser.parseString("""
			{"hitboxes": [{"target": "boss"}, {}], "ticks": {}, "values": {"power": 2, "angry": true, "word": "hi", "Not One": 1,
				"boss": 3}}""").getAsJsonObject(), 1);
		assertEquals(List.of("$this living", "$level level", "$boss living", "$power number", "$angry boolean", "$word string"),
			variables(rows, Rows.Kind.HITBOXES));
		assertEquals(List.of("$this living", "$level level", "$power number", "$angry boolean", "$word string", "$boss any"),
			variables(rows, Rows.Kind.TICKS));
		assertTrue(rows.variables(new Rows.Spot(Rows.Kind.HITBOXES, "1")).containsKey("target"));

		Schema schema = new Schema(id("rows/animations/slam"), IdSource.COMMON, rows.variables(new Rows.Spot(Rows.Kind.HITBOXES, "0")));
		String typed = "{\"actions\": [{\"type\": \"attack\", \"attacker\": ";
		assertEquals(List.of("$this", "$boss"), schema.complete(Cursor.at(typed + "}]}", typed.length())).stream().map(Completion::name)
			.filter(name -> name.startsWith("$")).toList());
	}

	private static Map<String, String> errors(String path, String json) {
		return Scripts.load(Map.of(id(path), JsonParser.parseString(json)), Side.SERVER, null).errors()
			.stream().collect(Collectors.toMap(LoadError::path, LoadError::message));
	}

	@Test
	void wrongValuesNameTheirField() {
		String attack = """
			{"priority": %s, "start": [{"type": "play_animation", "of": "$this", "animation": "$id", "speed": {"type": "add", "a": 1, "b": 2},
				"fade_in": "t", "lean": "yes", "fade_out": 2.5}]}""";
		assertTrue(errors("attacks/slam", attack.formatted(1)).keySet().containsAll(Set.of("start[0].fade_in", "start[0].lean")));
		Map<String, String> found = errors("attacks/slam", attack.formatted("\"high\""));
		assertEquals(Set.of("priority", "start[0].fade_in", "start[0].lean"), found.keySet());
		assertEquals("needs a number, but \"t\" is text", found.get("start[0].fade_in"));
		assertEquals(Set.of("priority"), errors("events/a", "{\"trigger\": \"entity_tick\", \"priority\": 2.5, \"actions\": []}").keySet());
	}

	@Test
	void fixedWordInputsArePickLists() {
		record Listed(String node, String input, IdKind kind, List<String> words, String block) {}
		String animation = "{\"type\": \"play_animation\", \"of\": \"$e\", \"animation\": \"ucmtest:swing\", ";
		List<Listed> listed = List.of(
			new Listed("attack", "hand", IdKind.HAND, List.of("main", "off"),
				"{\"type\": \"attack\", \"attacker\": \"$e\", \"target\": \"$e\", \"hand\": \"%s\"}"),
			new Listed("swing", "hand", IdKind.HAND, List.of("main", "off"), "{\"type\": \"swing\", \"of\": \"$e\", \"hand\": \"%s\"}"),
			new Listed("play_animation", "hand", IdKind.HAND, List.of("main", "off"), animation + "\"swing_time\": true, \"hand\": \"%s\"}"),
			new Listed("holding", "hand", IdKind.HOLDING_HAND, List.of("main", "off", "either"), "{\"type\": \"let\", \"name\": \"x\", "
				+ "\"value\": {\"type\": \"holding\", \"of\": \"$e\", \"item\": \"minecraft:stick\", \"hand\": \"%s\"}}"),
			new Listed("hitbox", "shape", IdKind.HITBOX_SHAPE, List.of("sphere", "arc", "box"),
				"{\"type\": \"hitbox\", \"of\": \"$e\", \"shape\": \"%s\", \"actions\": [], SIZE}"),
			new Listed("play_animation", "first_person", IdKind.FIRST_PERSON, List.of("vanilla", "model"), animation + "\"first_person\": \"%s\"}"));
		for (Listed list : listed) {
			assertEquals(list.kind(), Block.create(Constants.id(list.node())).nodeType().input(list.input()).ids(), list.node());
			assertEquals(list.words(), List.copyOf(IdSource.COMMON.ids(list.kind())), list.node());
			for (String word : list.words()) {
				String block = list.block().formatted(word).replace("SIZE",
					word.equals("box") ? "\"size\": {\"type\": \"vec3\", \"x\": 1, \"y\": 1, \"z\": 1}" : "\"range\": 3");
				assertEquals(Map.of(), errors("functions/f", "{\"params\": {\"e\": \"living\"}, \"body\": [" + block + "]}"), block);
			}
			// first_person takes animation ids too
			if (list.kind() == IdKind.FIRST_PERSON) continue;
			String block = list.block().formatted("left").replace("SIZE", "\"range\": 3");
			assertEquals(1, errors("functions/f", "{\"params\": {\"e\": \"living\"}, \"body\": [" + block + "]}").size(), block);
		}
	}

	@Test
	void badNamesAreErrors() {
		String message = "expected a name like \"my_var\"";
		assertEquals(Map.of("params.My Target", message), errors("functions/a", "{\"params\": {\"My Target\": \"any\", \"who\": \"any\"}, \"body\": []}"));
		assertEquals(message,
			errors("goals/a",
			"{\"entities\": \"minecraft:husk\", \"priority\": 2, \"state\": {\"My Target\": \"boolean\"}, \"can_start\": true}").get("state.My Target"));
	}

	@Test
	void rightValuesHaveNoErrors() throws IOException {
		try (Stream<Path> files = Files.walk(RESOURCES)) {
			for (Path file : files.filter(path -> path.toString().endsWith(".json")).toList()) {
				String path = RESOURCES.relativize(file).toString().replace(".json", "");
				assertEquals(List.of(), new Schema(id(path), IdSource.COMMON).check(JsonParser.parseString(Files.readString(file))), path);
			}
		}
		String override = """
			{"target": "x:events/a", "path": "actions", "replace": [{"type": "if", "condition": true, "then": ["$original"]}]}""";
		assertEquals(List.of(), new Schema(id("overrides/a"), IdSource.COMMON).check(JsonParser.parseString(override)));
	}

	@Test
	void mapsInTheEditor() {
		assertEquals(List.of(), new Schema(id("data/threat"), IdSource.COMMON).check(JsonParser.parseString("""
			{"type": "map<number>", "default": {"a": 1}}""")));
		List<Completion> vars = new Schema(id("functions/f"), IdSource.COMMON).variables("""
			{"params": {"m": "map<number>"}, "body": [{"type": "let", "name": "v", "value": {"type": "map_get", "map": "$m", "key": "a"}}, {"type": "set_var", "name": "v", "value": 1}]}""", "body[1].value");
		assertEquals("number", vars.stream().filter(v -> v.name().equals("$v")).findFirst().orElseThrow().type());
	}

	@Test
	void customTypesInTheEditor() {
		Map<ResourceLocation, ValueType> types = DataTypes.load(Map.of(id("types/manager"), JsonParser.parseString("""
			{"fields": {"combo": {"type": "number"}, "ready": {"type": "boolean"}}}""")), new ArrayList<>());
		IdSource ids = new IdSource() {
			@Override
			public Collection<String> ids(IdKind kind) {
				return List.of();
			}

			@Override
			public Map<ResourceLocation, ValueType> types() {
				return types;
			}

			@Override
			public ValueType keyType(ResourceLocation key) {
				return key.equals(id("fight")) ? types.get(id("manager")) : null;
			}
		};
		assertEquals(List.of("fields"), offered(ids, "types/new", "{\"|\"}"));
		assertEquals(List.of("type", "default"), offered(ids, "types/new", "{\"fields\": {\"x\": {\"|\"}}}"));
		assertTrue(offered(ids, "types/new", "{\"fields\": {\"x\": {\"type\": \"|\"}}}").containsAll(List.of("number", "ucmtest:manager", "list<ucmtest:manager>")));
		assertTrue(offered(ids, "data/fight", "{\"type\": \"|\"}").contains("ucmtest:manager"));
		assertEquals(List.of("combo", "ready"), offered(ids, "data/fight", "{\"type\": \"manager\", \"default\": {\"|\"}}"));
		for (String of : List.of("\"$o\"", "{\"type\": \"data\", \"key\": \"fight\", \"of\": \"$o\"}")) {
			assertEquals(List.of("combo", "ready"), offered(ids, "functions/f",
				"{\"params\": {\"o\": \"manager\"}, \"body\": [{\"type\": \"get_field\", \"of\": %s, \"field\": \"|\"}]}".formatted(of)));
		}
		assertEquals(List.of("fields.x.default"), new Schema(id("types/new"), ids).check(JsonParser.parseString("""
			{"fields": {"x": {"type": "manager", "default": {"combo": "a"}}}}""")).stream().map(LoadError::path).toList());
	}

	@Test
	void fieldsAreOfferedWhereverTheValueComesFrom() {
		Map<ResourceLocation, ValueType> types = DataTypes.load(Map.of(
			id("types/hit"), JsonParser.parseString("""
				{"fields": {"damage": {"type": "number"}}}"""),
			id("types/manager"), JsonParser.parseString("""
				{"fields": {"last": {"type": "hit"}, "all": {"type": "list<hit>"}}}""")), new ArrayList<>());
		IdSource ids = new IdSource() {
			@Override
			public Collection<String> ids(IdKind kind) {
				return List.of();
			}

			@Override
			public Map<ResourceLocation, ValueType> types() {
				return types;
			}

			@Override
			public ValueType keyType(ResourceLocation key) {
				return switch (key.getPath()) {
					case "hits" -> ValueType.list(types.get(id("hit")));
					case "named" -> ValueType.map(types.get(id("hit")));
					default -> types.get(id("manager"));
				};
			}

			@Override
			public ValueType returns(ResourceLocation function) {
				return function.equals(id("pick")) ? types.get(id("hit")) : null;
			}
		};
		String data = "{\"type\": \"data\", \"key\": \"%s\", \"of\": \"$o\"}";
		for (String of : List.of(
			"{\"type\": \"get_field\", \"of\": " + data.formatted("fight") + ", \"field\": \"last\"}",
			"{\"type\": \"list_get\", \"list\": " + data.formatted("hits") + ", \"index\": 0}",
			"{\"type\": \"map_get\", \"map\": " + data.formatted("named") + ", \"key\": \"a\"}",
			"{\"type\": \"list_get\", \"list\": {\"type\": \"list_filter\", \"list\": " + data.formatted("hits") + ", \"condition\": true}, \"index\": 0}",
			"{\"type\": \"list_get\", \"list\": {\"type\": \"map_values\", \"map\": " + data.formatted("named") + "}, \"index\": 0}",
			"{\"type\": \"list_get\", \"list\": [\"$h\"], \"index\": 0}",
			"{\"type\": \"select\", \"condition\": true, \"then\": \"$h\", \"else\": \"$h\"}",
			"\"$h\"",
			"{\"type\": \"call\", \"function\": \"ucmtest:pick\"}",
			"{\"type\": \"value\", \"value\": \"$h\"}",
			"{\"type\": \"do_then\", \"do\": [{\"type\": \"let\", \"name\": \"made\", \"value\": \"$h\"}], \"then\": \"$made\"}",
			"{\"type\": \"list_get\", \"list\": {\"type\": \"list_add\", \"list\": [], \"value\": \"$h\"}, \"index\": 0}")) {
			assertEquals(List.of("damage"), offered(ids, "functions/f",
				"{\"params\": {\"o\": \"entity\", \"h\": \"hit\"}, \"body\": [{\"type\": \"get_field\", \"of\": %s, \"field\": \"|\"}]}".formatted(of)), of);
		}
		assertEquals(List.of("damage"), offered(ids, "functions/f", """
			{"params": {"all": "list<hit>"}, "body": [{"type": "for_each", "list": "$all", "element": "one",
				"do": [{"type": "get_field", "of": "$one", "field": "|"}]}]}"""));
		assertEquals(List.of("damage"), new Schema(id("functions/f"), ids).fields("""
			{"params": {"h": "hit"}, "body": [{"type": "let", "name": "n", "value": {"type": "get_field", "of": "$h", "field": ""}}]}""",
			"body[0].value.field"));
	}

	private static List<String> offered(IdSource ids, String file, String text) {
		return new Schema(id(file), ids).complete(Cursor.at(text.replace("|", ""), text.indexOf('|'))).stream().map(Completion::name).toList();
	}

	@Test
	void copiesGetFreeIds() {
		ScriptFile file = decode("events/a", EVENT);
		String let = file.get("actions[0]").encode().toString();
		assertTrue(file.paste("actions[0]", Block.parse(let)));
		assertTrue(file.paste("actions", Block.parse(let)));
		file.insert("actions", 0, file.freeIds(Block.parse(let), null));
		List<String> ids = ((Slot.ListOf) file.get("actions")).items().stream().map(item -> ((Block) item).id()).filter(Objects::nonNull).toList();
		assertEquals(Set.of("start", "start_2", "start_3", "start_4"), Set.copyOf(ids));
		assertEquals(4, ids.size());
		assertEquals(List.of(), new Schema(id("events/a"), IdSource.COMMON).check(file.encode()));
	}

	@Test
	void pastingOverABlockKeepsItsId() {
		ScriptFile file = decode("functions/f", """
			{"params": {}, "returns": "number", "body": [], "result": {"type": "add", "id": "sum", "a": 1, "b": 2}}""");
		assertTrue(file.paste("result", Block.parse(file.get("result").encode().toString())));
		assertEquals("sum", ((Block) file.get("result")).id());
	}

	@Test
	void argumentNamesNoPathCanReach() {
		ScriptFile file = decode("functions/f", """
			{"body": [{"type": "call", "function": "ucmtest:g", "args": {
				"x": {"type": "add", "a": 1, "b": 2}, "my.arg": {"type": "add", "a": 1, "b": 2}, "a[0]": 1}}]}""");
		assertInstanceOf(Block.class, file.find(ScriptFile.argPath("body[0].args", "x")));
		for (String key : List.of("my.arg", "a[0]", "a]", "")) assertNull(ScriptFile.argPath("body[0].args", key), key);
	}
}
