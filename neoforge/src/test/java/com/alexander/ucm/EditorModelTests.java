package com.alexander.ucm;

import com.alexander.ucm.editor.model.Block;
import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.editor.model.Slot;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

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
	void metaAndIds() {
		Block block = (Block) decode("events/a", EVENT).get("actions[0]");
		assertEquals("start", block.id());
		assertEquals(JsonParser.parseString("{\"comment\": \"hello\", \"x\": 4}"), block.meta());
		assertEquals("let", block.type());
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
		assertTrue(Block.palette().get("flow").contains(ResourceLocation.fromNamespaceAndPath("ucm", "repeat")));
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
		Block swing = Block.create(ResourceLocation.fromNamespaceAndPath("ucm", "swing"));
		assertEquals(JsonParser.parseString("{\"type\": \"swing\", \"of\": \"$this\"}"), swing.encode());
		Block get = Block.create(ResourceLocation.fromNamespaceAndPath("ucm", "get"));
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
		var palette = Block.palette();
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
}
