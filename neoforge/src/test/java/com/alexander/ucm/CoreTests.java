package com.alexander.ucm;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationCarry;
import com.alexander.ucm.anim.AnimationRows;
import com.alexander.ucm.anim.AnimationSkip;
import com.alexander.ucm.anim.AnimationStop;
import com.alexander.ucm.anim.AnimationWindow;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ScriptFunction;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.alexander.ucm.store.Table;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoreTests {
	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmtest", path);
	}

	private static Scripts load(String... pathsAndJson) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		for (int i = 0; i < pathsAndJson.length; i += 2) {
			files.put(id(pathsAndJson[i]), JsonParser.parseString(pathsAndJson[i + 1]));
		}
		return Scripts.load(files, Side.SERVER, null);
	}

	private static Object call(Scripts scripts, String function, Object... args) {
		ScriptFunction fn = scripts.function(id(function));
		assertNotNull(fn, function + " didn't load, errors: " + scripts.errors());
		return fn.invoke(new Ctx(0, 100_000), args);
	}

	private static void assertNoErrors(Scripts scripts) {
		assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
	}

	@Test
	void shorthand() {
		String value = """
			{"type": "add", "a": 2, "b": {"type": "multiply", "a": "$x", "b": 3}}""";
		Scripts scripts = load("functions/t1", """
			{"params": {"x": "number"}, "returns": "number", "value": %s}""".formatted(value));
		assertNoErrors(scripts);
		assertEquals(14.0, call(scripts, "t1", 4.0), "add(2, mul($x, 3)) with x=4");

		List<LoadError> errors = new ArrayList<>();
		JsonElement json = JsonParser.parseString(value);
		assertEquals(json, new Parser(id("functions/t1"), errors).expr(json, "value").encode(), "encoded ast");
	}

	@Test
	void firstPerson() {
		ResourceLocation own = id("own");
		assertEquals(new Moves.View(null, false), Moves.view(JsonParser.parseString("\"vanilla\"")));
		assertEquals(new Moves.View(null, true), Moves.view(JsonParser.parseString("\"model\"")));
		assertEquals(new Moves.View(own, false), Moves.view(JsonParser.parseString("\"ucmtest:own\"")));
		assertEquals(new Moves.View(own, true), Moves.view(JsonParser.parseString("{\"model\": \"ucmtest:own\"}")));

		String play = """
			{"params": {"e": "living"}, "body": [{"type": "play_animation", "of": "$e", "animation": "ucmtest:swing", "first_person": %s}]}""";
		for (String view : List.of("\"vanilla\"", "\"model\"", "\"ucmtest:own\"", "{\"model\": \"ucmtest:own\"}")) {
			assertNoErrors(load("functions/play", play.formatted(view)));
		}
		for (String view : List.of("\"Not An Id\"", "{\"model\": \"vanilla hands\"}", "{\"model\": \"ucmtest:own\", \"hands\": 1}")) {
			assertEquals(1, load("functions/play", play.formatted(view)).errors().size(), view);
		}
	}

	@Test
	void flow() {
		Scripts scripts = load("functions/flow", """
			{
				"returns": "number",
				"body": [
					{"type": "let", "name": "total", "value": 0},
					{"type": "repeat", "count": 3, "index": "i", "do": [
						{"type": "set_var", "name": "total", "value": {"type": "add", "a": "$total", "b": "$i"}}
					]},
					{"type": "for_each", "list": [10, 20], "element": "n", "do": [
						{"type": "set_var", "name": "total", "value": {"type": "add", "a": "$total", "b": "$n"}}
					]},
					{"type": "if", "condition": {"type": "greater", "a": "$total", "b": 30},
						"then": [{"type": "set_var", "name": "total", "value": {"type": "multiply", "a": "$total", "b": 2}}],
						"else": [{"type": "set_var", "name": "total", "value": 0}]
					},
					{"type": "while", "condition": {"type": "less", "a": "$total", "b": 100}, "do": [
						{"type": "set_var", "name": "total", "value": {"type": "add", "a": "$total", "b": 1}}
					]}
				],
				"result": {"type": "select", "condition": {"type": "equals", "a": "$total", "b": 100}, "then": "$total", "else": -1}
			}""", "functions/text", """
			{
				"returns": "string",
				"value": {"type": "concat", "parts": ["x=", {"type": "list_get", "list": [1, 2, 3], "index": 1}, " n=",
					{"type": "list_size", "list": [1, 2]}, " ", "$$5"]}
			}""");
		assertNoErrors(scripts);
		assertEquals(100.0, call(scripts, "flow"), "flow result");
		assertEquals("x=2 n=2 $5", call(scripts, "text"), "text result");
	}

	@Test
	void translate() {
		Scripts scripts = load("functions/hello", """
			{"returns": "text", "value": {"type": "translate", "key": "mine.hello", "with": [3, "you", {"type": "translate", "key": "mine.friend"}]}}""");
		assertNoErrors(scripts);
		assertEquals(Component.translatable("mine.hello", "3", "you", Component.translatable("mine.friend")), call(scripts, "hello"));
	}

	@Test
	void typeError() {
		Scripts scripts = load("functions/bad", """
			{"returns": "number", "body": [{"type": "if", "condition": 5, "then": []}], "result": 1}""", "functions/good", """
			{"returns": "number", "value": 7}""");
		assertEquals(1, scripts.errors().size(), "error count " + scripts.errors());
		LoadError error = scripts.errors().get(0);
		assertEquals(id("functions/bad"), error.file(), "error file");
		assertEquals("body[0].condition", error.path(), "error path");
		assertNull(scripts.function(id("bad")), "bad function was skipped");
		assertEquals(7.0, call(scripts, "good"), "good function still loads");
	}

	@Test
	void budget() {
		Scripts scripts = load("functions/forever", """
			{"body": [{"type": "while", "condition": true, "do": []}]}""", "functions/fib", """
			{"params": {"n": "number"}, "returns": "number", "value": {"type": "select", "condition": {"type": "less", "a": "$n", "b": 2},
				"then": "$n", "else": {"type": "add",
				"a": {"type": "call", "function": "ucmtest:fib", "args": {"n": {"type": "subtract", "a": "$n", "b": 1}}},
				"b": {"type": "call", "function": "ucmtest:fib", "args": {"n": {"type": "subtract", "a": "$n", "b": 2}}}
			}}}""", "functions/good", """
			{"returns": "number", "value": 3}""");
		assertNoErrors(scripts);
		assertBudget(() -> call(scripts, "forever"), "infinite while");
		assertBudget(() -> call(scripts, "fib", 40.0), "value only recursion");
		assertEquals(3.0, call(scripts, "good"), "later run");
	}

	private static void assertBudget(Executable run, String what) {
		ScriptException thrown = assertThrows(ScriptException.class, run, what + " should hit the step budget");
		assertTrue(thrown.getMessage().contains("step budget"), what + " should hit the step budget");
	}

	@Test
	void functionCall() {
		Scripts scripts = load("functions/double", """
			{"params": {"amount": "number"}, "returns": "number", "value": {"type": "multiply", "a": "$amount", "b": 2}}""", "functions/caller", """
			{"returns": "number", "value": {"type": "call", "function": "ucmtest:double", "args": {"amount": 21}}}""", "functions/wrong", """
			{"returns": "number", "value": {"type": "call", "function": "ucmtest:double", "args": {"amount": true}}}""", "functions/bare", """
			{"returns": "number", "value": {"type": "call", "function": "double", "args": {"amount": 4}}}""");
		assertEquals(42.0, call(scripts, "caller"), "typed call");
		assertEquals(8.0, call(scripts, "bare"), "bare id calls a function in the same namespace");
		assertEquals(1, scripts.errors().size(), "error count " + scripts.errors());
		LoadError error = scripts.errors().get(0);
		assertEquals(id("functions/wrong"), error.file(), "error file");
		assertEquals("value.args.amount", error.path(), "error path");
	}

	@Test
	void brokenCallee() {
		Scripts scripts = load("functions/broken", """
			{"body": [{"type": "if", "condition": 5, "then": []}]}""", "functions/uses_broken", """
			{"returns": "number", "body": [{"type": "call", "function": "ucmtest:broken"}], "result": 1}""", "events/uses_broken", """
			{"trigger": "entity_tick", "actions": [{"type": "call", "function": "ucmtest:broken"}]}""");
		assertEquals(3, scripts.errors().size(), "error count " + scripts.errors());
		assertNull(scripts.function(id("uses_broken")), "caller of a broken function was skipped");
		for (String caller : List.of("functions/uses_broken", "events/uses_broken")) {
			LoadError error = scripts.errors().stream().filter(e -> e.file().equals(id(caller))).findFirst().orElse(null);
			assertTrue(error != null && error.message().contains("ucmtest:broken"),
				caller + " should fail naming the callee, errors: " + scripts.errors());
		}
	}

	@Test
	void override() {
		Scripts scripts = load("functions/knob", """
			{"returns": "number", "value": {"type": "value", "id": "base", "value": 5}}""", "overrides/double_knob", """
			{"target": "ucmtest:functions/knob#base", "replace": {"type": "multiply", "a": "$original", "b": 2}}""", "overrides/missing", """
			{"target": "ucmtest:functions/knob#nope", "replace": 1}""");
		assertEquals(10.0, call(scripts, "knob"), "wrapped original");
		assertEquals(1, scripts.errors().size(), "error count " + scripts.errors());
		assertEquals(id("overrides/missing"), scripts.errors().get(0).file(), "missing target names the override");
	}

	@Test
	void overrideError() {
		Scripts scripts = load("functions/knob", """
			{"returns": "number", "value": {"type": "value", "id": "base", "value": 5}}""", "overrides/bad_knob", """
			{"target": "ucmtest:functions/knob#base", "replace": {"type": "multiply", "a": "$original", "b": true}}""");
		assertEquals(2, scripts.errors().size(), "error count " + scripts.errors());
		LoadError error = scripts.errors().get(0);
		assertEquals(id("overrides/bad_knob"), error.file(), "error file");
		assertEquals("replace.b", error.path(), "error path");
		LoadError disabled = scripts.errors().get(1);
		assertEquals(id("functions/knob"), disabled.file(), "disabled target file");
		assertTrue(disabled.message().contains("ucmtest:overrides/bad_knob"), "target error names the override: " + disabled);

		scripts = load("functions/knob", """
			{"returns": "number", "value": {"type": "abs", "id": "base", "value": -5}}""", "overrides/not_knob", """
			{"target": "ucmtest:functions/knob#base", "replace": {"type": "not", "value": "$original"}}""");
		assertEquals(2, scripts.errors().size(), "error count " + scripts.errors());
		error = scripts.errors().get(0);
		assertEquals(id("overrides/not_knob"), error.file(), "$original type error file");
		assertEquals("replace.value", error.path(), "$original type error path");

		scripts = load("functions/knob", """
			{"params": {"e": "entity"}, "returns": "number", "value": {"type": "get", "id": "base", "property": "ucm:helth", "of": "$e"}}""",
				"overrides/fine_knob", """
			{"target": "ucmtest:functions/knob#base", "replace": {"type": "multiply", "a": "$original", "b": 2}}""");
		assertEquals(1, scripts.errors().size(), "target's own mistake shouldn't blame the override: " + scripts.errors());
		error = scripts.errors().get(0);
		assertEquals(id("functions/knob"), error.file(), "original node error file");
		assertEquals("value.property", error.path(), "original node error path");

		Scripts far = load("functions/knob", """
			{"returns": "number", "value": {"type": "abs", "id": "base", "value": -5}}""", "overrides/far_knob", """
			{"target": "ucmtest:functions/knob#base", "replace": {"type": "list_get", "list": [1], "index": "$original"}}""");
		assertNoErrors(far);
		ScriptException thrown = assertThrows(ScriptException.class, () -> call(far, "knob"), "runtime error should name the override");
		assertTrue(thrown.getMessage().startsWith("ucmtest:overrides/far_knob at replace:"),
			"runtime error should name the override, got " + thrown.getMessage());
	}

	@Test
	void overridePath() {
		Scripts scripts = load("functions/knob", """
			{"returns": "number", "value": {"type": "add", "a": 5, "b": {"type": "multiply", "a": 2, "b": 3}}}""", "overrides/a", """
			{"target": "ucmtest:functions/knob", "path": "value.a", "replace": {"type": "multiply", "a": "$original", "b": 10}}""", "overrides/b", """
			{"target": "ucmtest:functions/knob", "path": "value.b", "replace": {"type": "subtract", "a": "$original", "b": 1}}""", "overrides/c", """
			{"target": "ucmtest:functions/knob", "path": "value.b.a", "priority": 1, "replace": 4}""", "overrides/d", """
			{"target": "ucmtest:functions/knob", "path": "value.a", "priority": 1, "replace": {"type": "add", "a": "$original", "b": "$original"}}""");
		assertNoErrors(scripts);
		assertEquals(111.0, call(scripts, "knob"), "(5 * 10) twice, plus 4 * 3 - 1");
	}

	@Test
	void overrideIdPath() {
		Scripts scripts = load("functions/knob", """
			{"returns": "number", "value": {"type": "add", "a": 100, "b": {"type": "add", "id": "base", "a": 1, "b": 2}}}""", "overrides/field", """
			{"target": "ucmtest:functions/knob#base", "path": "b", "replace": {"type": "multiply", "a": "$original", "b": 10}}""", "overrides/block", """
			{"target": "ucmtest:functions/knob#base", "replace": {"type": "multiply", "a": "$original", "b": 2}}""");
		assertNoErrors(scripts);
		assertEquals(142.0, call(scripts, "knob"), "100 + (1 + 2 * 10) * 2");
	}

	@Test
	void overrideSetting() {
		Scripts scripts = load("events/tick", """
			{"trigger": "entity_tick", "priority": 2, "actions": []}""", "overrides/priority", """
			{"target": "ucmtest:events/tick", "path": "priority", "replace": 7}""", "functions/size", """
			{"returns": "number", "value": {"type": "length", "vec": {"type": "vec3", "y": 3}}}""", "overrides/left_out", """
			{"target": "ucmtest:functions/size", "path": "value.vec.x", "replace": 4}""");
		assertNoErrors(scripts);
		assertEquals(7, scripts.events(Triggers.ENTITY_TICK).all().get(0).priority(), "event priority");
		assertEquals(5.0, call(scripts, "size"), "x was left out");
	}

	@Test
	void overridePathErrors() {
		Scripts scripts = load("functions/fine", """
			{"returns": "number", "value": {"type": "add", "a": 1, "b": {"type": "abs", "value": -2}}}""", "overrides/nowhere", """
			{"target": "ucmtest:functions/fine", "path": "value.c.d", "replace": 1}""", "overrides/gone", """
			{"target": "ucmtest:functions/fine", "path": "value.b.value", "priority": 1, "replace": 1}""", "overrides/around", """
			{"target": "ucmtest:functions/fine", "path": "value.b", "replace": 5}""", "functions/unknown", """
			{"returns": "number", "value": {"type": "add", "a": 1, "b": 2}}""", "overrides/unknown", """
			{"target": "ucmtest:functions/unknown", "path": "value.b", "replace": {"type": "abs", "value": 1, "valeu": 2}}""", "functions/wrong", """
			{"returns": "number", "value": {"type": "add", "a": 1, "b": 2}}""", "overrides/wrong", """
			{"target": "ucmtest:functions/wrong", "path": "value.b", "replace": {"type": "not", "value": true}}""", "events/tick", """
			{"trigger": "entity_tick", "actions": []}""", "overrides/setting", """
			{"target": "ucmtest:events/tick", "path": "priority", "replace": "high"}""", "functions/list", """
			{"body": [{"type": "if", "condition": true, "then": []}]}""", "overrides/list", """
			{"target": "ucmtest:functions/list", "path": "body", "replace": ["$original"]}""", "goals/slam", """
			{"entities": "minecraft:zombie", "priority": 1, "can_start": true, "phases": [{"name": "a", "start": []}]}""", "overrides/phase", """
			{"target": "ucmtest:goals/slam", "path": "phases[0]", "replace": {"name": "b", "start": [{"type": "nope"}]}}""");
		assertEquals(6.0, call(scripts, "fine"), "an override with no place to go leaves the rest alone");
		assertEquals(Set.of("overrides/nowhere at path", "overrides/gone at path",
			"overrides/unknown at replace.valeu", "functions/unknown", "overrides/wrong at replace", "functions/wrong",
			"events/tick at priority", "overrides/setting at replace", "events/tick", "overrides/list at replace[0]", "functions/list",
			"overrides/phase at replace.start[0].type", "goals/slam"),
			scripts.errors().stream().map(e -> new Where(e.file(), e.path()).toString().replace("ucmtest:", "")).collect(Collectors.toSet()),
				"errors " + scripts.errors());
		for (String[] pair : new String[][] {{"functions/unknown", "overrides/unknown"}, {"functions/wrong", "overrides/wrong"},
			{"events/tick", "overrides/setting"}, {"goals/slam", "overrides/phase"}}) {
			assertTrue(scripts.errors().contains(new LoadError(id(pair[0]), "", "disabled because override ucmtest:" + pair[1] + " failed")),
				pair[0] + " names its override: " + scripts.errors());
		}
	}

	@Test
	void fileErrors() {
		Scripts scripts = load("event/typo", """
			{"trigger": "entity_tick", "actions": []}""", "overrides/typo", """
			{"target": "ucmtest:functions/f#x", "priorty": 5, "replace": 1}""", "functions/caps", """
			{"params": {"Amount": "number"}, "returns": "number", "value": 1}""");
		assertEquals(3, scripts.errors().size(), "error count " + scripts.errors());
		for (String[] expected : new String[][] {{"event/typo", ""}, {"overrides/typo", "priorty"}, {"functions/caps", "params.Amount"}}) {
			boolean found = scripts.errors().stream().anyMatch(e -> e.file().equals(id(expected[0])) && e.path().equals(expected[1]));
			assertTrue(found, expected[0] + " should fail at '" + expected[1] + "', errors: " + scripts.errors());
		}
	}

	@Test
	void motionLimit() {
		for (String property : List.of("motion_x", "motion_y", "motion_z")) {
			Scripts scripts = load("functions/fast", """
				{"params": {"e": "entity"}, "body": [{"type": "set", "property": "ucm:%s", "of": "$e", "value": 11}]}""".formatted(property));
			assertNoErrors(scripts);
			ScriptException thrown = assertThrows(ScriptException.class, () -> call(scripts, "fast", new Object[] {null}),
				property + " above 10 should throw");
			assertTrue(thrown.getMessage().contains(property), "message should name " + property + ", got " + thrown.getMessage());
			assertTrue(thrown.getMessage().contains("the limit is 10.0"), "message should give the limit, got " + thrown.getMessage());
		}
		Scripts scripts = load("functions/fast", """
			{"params": {"e": "entity"}, "body": [{"type": "set", "property": "ucm:motion", "of": "$e", "value": {"type": "vec3", "y": 11}}]}""");
		assertNoErrors(scripts);
		ScriptException thrown = assertThrows(ScriptException.class, () -> call(scripts, "fast", new Object[] {null}),
			"motion above 10 on one axis should throw");
		assertTrue(thrown.getMessage().contains("motion") && thrown.getMessage().contains("the limit is 10.0"),
			"message should name motion and the limit, got " + thrown.getMessage());
	}

	@Test
	void mobOnlyProperty() {
		Scripts scripts = load("functions/living", """
			{"params": {"e": "living"}, "body": [{"type": "set", "property": "no_ai", "of": "$e", "value": true}]}""", "functions/mob", """
			{"params": {"e": "entity"}, "body": [{"type": "set", "property": "no_ai", "of": {"type": "as_mob", "entity": "$e"}, "value": true}]}""");
		assertEquals(1, scripts.errors().size(), "error count " + scripts.errors());
		assertEquals(id("functions/living"), scripts.errors().get(0).file(), "file of " + scripts.errors());
		assertEquals("body[0].of", scripts.errors().get(0).path(), "path of " + scripts.errors());
		assertNotNull(scripts.function(id("mob")), "as_mob version should load");
	}

	@Test
	void errorsSayWhatToDo() {
		Scripts scripts = load("functions/empty", """
			{"params": {"e": "entity"}, "body": [{"type": "set", "property": "motion", "of": "$e",
				"value": {"type": "vec_scale", "vec": {"type": "vec3"}}}]}""", "functions/math", """
			{"params": {"v": "vec3"}, "body": [{"type": "let", "name": "n", "value": {"type": "multiply", "a": "$v", "b": 2}}]}""", "functions/mob", """
			{"params": {"e": "entity"}, "body": [{"type": "stop_moving", "of": "$e"}]}""", "functions/typo", """
			{"params": {"amount": "number"}, "returns": "number", "value": "$amuont"}""", "functions/word", """
			{"returns": "number", "value": "lots"}""", "functions/later", """
			{"body": [{"type": "let", "name": "n", "value": {"type": "add", "a": 1, "b": true}}, {"type": "let", "name": "m", "value": "$n"}]}""");
		Map<String, String> errors = scripts.errors().stream().collect(Collectors.toMap(e -> e.file().getPath() + " " + e.path(), LoadError::message));
		assertEquals(Map.of(
			"functions/empty body[0].value.factor", "missing, it needs a number",
			"functions/later body[0].value.b", "needs a number, but true is true or false",
			"functions/math body[0].value.a", "needs a number, but this is a vector. Vectors have their own math: vec_add, vec_subtract and vec_scale",
			"functions/mob body[0].of", "needs a mob, but this is an entity. Put it in as_mob first",
			"functions/typo value", "there's no variable $amuont here, only $amount",
			"functions/word value", "needs a number, but \"lots\" is text"), errors);
	}

	@Test
	void dataKeyErrors() {
		Scripts scripts = load("data/mana", """
			{"type": "number", "default": 10}""", "data/target", """
			{"type": "living"}""", "functions/undeclared", """
			{"params": {"e": "entity"}, "body": [{"type": "store", "key": "rage", "of": "$e", "value": 1}]}""", "functions/wrong_type", """
			{"params": {"e": "entity"}, "body": [{"type": "store", "key": "mana", "of": "$e", "value": "lots"}]}""", "functions/good", """
			{"params": {"e": "entity"}, "returns": "number", "value": {"type": "data", "key": "ucmtest:mana", "of": "$e"}}""");
		assertEquals(3, scripts.errors().size(), "error count " + scripts.errors());
		for (String[] expected : new String[][] {{"data/target", "type"}, {"functions/undeclared", "body[0].key"},
			{"functions/wrong_type", "body[0].value"}}) {
			boolean found = scripts.errors().stream().anyMatch(e -> e.file().equals(id(expected[0])) && e.path().equals(expected[1]));
			assertTrue(found, expected[0] + " should fail at '" + expected[1] + "', errors: " + scripts.errors());
		}
		assertNull(scripts.key(id("target")), "entity key was skipped");
		assertEquals(10.0, scripts.key(id("mana")).fallback(), "mana default");
		assertNotNull(scripts.function(id("good")), "good function still loads");
	}

	@Test
	void customTypeErrors() {
		String field = "{\"fields\": {\"x\": %s}}";
		String get = "{\"params\": {\"o\": \"good\"}, \"returns\": \"number\", \"value\": {\"type\": \"get_field\", \"of\": \"$o\", \"field\": \"y\"}}";
		Scripts scripts = load(
			"types/good", field.formatted("{\"type\": \"number\"}"),
			"types/entity", field.formatted("{\"type\": \"list<mob>\"}"),
			"types/wrong", field.formatted("{\"type\": \"number\", \"default\": \"a\"}"),
			"types/unknown", field.formatted("{\"type\": \"nothing\"}"),
			"types/a", field.formatted("{\"type\": \"list<b>\"}"),
			"types/b", field.formatted("{\"type\": \"map<ucmtest:a>\"}"),
			"data/unknown", "{\"type\": \"nope\"}",
			"data/extra", "{\"type\": \"good\", \"default\": {\"z\": 1}}",
			"functions/get", get,
			"functions/make", "{\"body\": [{\"type\": \"new_object\", \"data_type\": \"nope\"}]}");
		Map<String, String> errors = scripts.errors().stream().collect(Collectors.toMap(e -> e.file().getPath() + " " + e.path(), LoadError::message));
		assertEquals(Map.of(
			"types/entity fields.x.type", "entities can't be stored, the entity could be gone by the time it's read",
			"types/wrong fields.x.default", "expected a number value",
			"types/unknown fields.x.type", "unknown type \"nothing\"",
			"types/a fields.x.type", "ucmtest:b failed to load",
			"types/b fields.x.type", "a type can't contain itself: ucmtest:a > ucmtest:b > ucmtest:a",
			"data/unknown type", "unknown type \"nope\"",
			"data/extra default", "expected a ucmtest:good value",
			"functions/get value.field", "ucmtest:good has no field 'y', only x",
			"functions/make body[0].data_type", "unknown data type 'ucmtest:nope', declare it in data/ucmtest/ucm/types/nope.json"), errors);
	}

	private static Table table(List<LoadError> errors, String... copies) {
		List<Table.Copy> packs = new ArrayList<>();
		for (String json : copies) packs.add(new Table.Copy("pack" + packs.size(), JsonParser.parseString(json)));
		return Table.merge(id("tables/stun"), packs, Map.of(), errors);
	}

	@Test
	void packKeyInputs() {
		Scripts scripts = load(
			"keys/dash", "{\"name\": \"Dash\"}",
			"keys/wrong", "{\"name\": \"Wrong\", \"default\": \"g\"}",
			"animations/moves", """
				{
					"animations": {"animation.roll": {"animation_length": 1, "bones": {}}},
					"ucm": {"animation.roll": {"stops": [{"from": 0, "input": "ucmtest:gone"}, {"from": 0.5, "input": "ucmtest:dash"}]}}
				}""",
			"attacks/roll", "{\"input\": \"ucmtest:dash\", \"start\": []}",
			"attacks/lost", "{\"input\": \"ucmtest:gone\", \"start\": []}",
			"events/lost", "{\"trigger\": \"key_released\", \"key\": \"gone\", \"actions\": []}");
		Move.Trigger dash = new Move.Trigger(id("dash"));
		assertEquals(dash, scripts.attacks().attack(id("roll")).input(), "input of the attack");
		assertEquals(List.of(new AnimationStop(1, 0.5F, 1, dash)), scripts.animationStops().get(id("roll")), "stops rows with a known key");
		assertEquals(List.of("attacks/lost input", "events/lost key", "animations/moves ucm.animation.roll.stops[0].input", "keys/wrong default")
			.stream().sorted().toList(),
			scripts.errors().stream().map(e -> e.file().getPath() + " " + e.path()).sorted().toList(), () -> "errors: " + scripts.errors());
	}

	@Test
	void tablesMerge() {
		String base = """
			{"keys": "text", "type": "number", "default": 0.1, "entries": {"slash": 1, "bash": 2}}""";
		List<LoadError> errors = new ArrayList<>();
		Table added = table(errors, base, """
			{"entries": {"slash": 5, "fire": 3}}""");
		assertEquals(List.of(List.of(5.0), List.of(2.0), List.of(3.0), List.of()),
			Stream.of("slash", "bash", "fire", "ice").map(added::matches).toList(), "added entries");
		Table replaced = table(errors, base, """
			{"replace": true, "entries": {"fire": 3}}""");
		assertEquals(List.of(List.of(), List.of(3.0)), Stream.of("slash", "fire").map(replaced::matches).toList(), "replaced entries");
		assertEquals(0.1, replaced.fallback(), "default after a replace");
		assertEquals(List.of(), errors);

		Table kept = table(errors, base, """
			{"type": "string", "entries": {"slash": "5"}}""", """
			{"entries": {"bash": "lots"}}""", """
			{"entries": {"fire": 3}}""");
		assertEquals(List.of(List.of(1.0), List.of(2.0), List.of(3.0)), Stream.of("slash", "bash", "fire").map(kept::matches).toList());
		assertEquals(List.of("ucmtest:tables/stun at type: is string here, but number in another pack (in pack1)",
			"ucmtest:tables/stun at entries.bash: expected a number value (in pack2)"), errors.stream().map(LoadError::toString).toList());

		errors.clear();
		Table readable = Table.merge(id("tables/stun"), List.of(new Table.Copy("pack0", JsonParser.parseString(base)),
			new Table.Copy("pack1", null)), Map.of(), errors);
		assertEquals(List.of(1.0), readable.matches("slash"), "next to a file that isn't json");
		assertEquals(List.of("ucmtest:tables/stun: isn't valid JSON, the log says where (in pack1)"), errors.stream().map(LoadError::toString).toList());
	}

	@Test
	void vectorMath() {
		Scripts scripts = load("functions/dist", """
			{"params": {"a": "vec3", "b": "vec3"}, "returns": "number", "value": {"type": "distance", "a": "$a", "b": "$b"}}""", "functions/dir", """
			{"params": {"a": "vec3", "b": "vec3"}, "returns": "vec3", "value": {"type": "direction_to", "a": "$a", "b": "$b"}}""", "functions/norm", """
			{"params": {"v": "vec3"}, "returns": "vec3", "value": {"type": "normalize", "vec": "$v"}}""", "functions/combo", """
			{"params": {"a": "vec3", "b": "vec3"}, "returns": "vec3",
				"value": {"type": "vec_scale", "vec": {"type": "vec_subtract", "a": {"type": "vec_add", "a": "$a", "b": "$b"}, "b": "$a"},
				"factor": 2}}""");
		assertNoErrors(scripts);
		assertEquals(5.0, call(scripts, "dist", new Vec3(1, 2, 3), new Vec3(4, 6, 3)), "distance of (1,2,3) and (4,6,3)");
		assertEquals(new Vec3(0.6, 0.8, 0), call(scripts, "dir", new Vec3(1, 2, 3), new Vec3(4, 6, 3)), "direction from (1,2,3) to (4,6,3)");
		assertEquals(Vec3.ZERO, call(scripts, "dir", new Vec3(1, 2, 3), new Vec3(1, 2, 3)), "direction to the same point");
		assertEquals(Vec3.ZERO, call(scripts, "norm", Vec3.ZERO), "zero stays zero");
		assertEquals(new Vec3(0, 0, 1), call(scripts, "norm", new Vec3(0, 0, 9)), "normalize (0,0,9)");
		assertEquals(new Vec3(8, 10, 2), call(scripts, "combo", new Vec3(1, 1, 1), new Vec3(4, 5, 1)), "scale((a + b) - a, 2) is b * 2");
	}

	@Test
	void animationEventErrors() {
		Scripts scripts = load("functions/broken", """
			{"body": [{"type": "call", "function": "missing"}]}""", "animations/slam", """
			{
				"animations": {"animation.slam": {"animation_length": 1, "bones": {}}},
				"ucm": {
					"animation.old_name": {"events": {}},
					"animation.slam": {
						"sounds": {},
						"events": {
							"0.5": [{"type": "store", "key": "missing", "of": "$this", "value": 1}],
							"0.75": [{"type": "call", "function": "broken"}],
							"1": [{"type": "stop_animation", "of": "$this"}],
							"-0.5": [{"type": "stop_animation", "of": "$this"}],
							"1.5": [{"type": "stop_animation", "of": "$this"}],
							"soon": [{"type": "stop_animation", "of": "$this"}]
						}
					}
				}
			}""", "animations/wave", """
			{"animations": {"animation.wave": {"animation_length": 1, "bones": {}}}, "ucm": []}""");
		List<String> spots = scripts.errors().stream().filter(error -> error.file().equals(id("animations/slam"))).map(LoadError::path).sorted().toList();
		assertEquals(List.of("ucm.animation.old_name", "ucm.animation.slam.events.-0.5", "ucm.animation.slam.events.0.5[0].key",
			"ucm.animation.slam.events.0.75", "ucm.animation.slam.events.1.5", "ucm.animation.slam.events.soon", "ucm.animation.slam.sounds"),
			spots, () -> "errors: " + scripts.errors());
		assertNotNull(scripts.animation(id("slam")), "the animation didn't load");
		assertEquals(List.of("ucm"), scripts.errors().stream().filter(error -> error.file().equals(id("animations/wave"))).map(LoadError::path)
			.toList(), "\"ucm\" as a list");
		assertNotNull(scripts.animation(id("wave")), "the other animation didn't load");
		assertEquals(1, scripts.animationEvents().get(id("slam")).size(), "events that are fine");
	}

	@Test
	void hitboxRowErrors() {
		Scripts scripts = load("animations/slam", """
			{
				"animations": {"animation.slam": {"animation_length": 1, "bones": {}}},
				"ucm": {"animation.slam": {"hitboxes": [
					{"from": 0.25, "to": 0.4, "shape": "arc", "range": 3, "keyframes": {"0.25": {"yaw": -60}, "0.4": {"yaw": 60}},
						"actions": [{"type": "stop_animation", "of": "$target"}]},
					{"from": 0.5, "to": 0.5, "shape": "sphere", "range": 3, "actions": []},
					{"from": 0.5, "to": 1.5, "shape": "sphere", "range": 3, "actions": []},
					{"from": 0.5, "to": 1, "shape": "cone", "range": 3, "actions": []},
					{"from": 0.5, "to": 1, "shape": "sphere", "range": 3, "damage": 2, "actions": []},
					{"from": 0.5, "to": 1, "shape": "sphere", "range": 3},
					{"from": 0.5, "to": 1, "shape": "sphere", "range": 3, "keyframes": {"0.25": {"range": 1}, "1": {"range": 3}}, "actions": []},
					{"from": 0.5, "to": 1, "shape": "blade", "hand": "left", "part": [0.5, 0.5], "yaw": 10, "actions": []},
					{"from": 0.5, "to": 1, "shape": "sphere", "range": 3, "hand": "off", "part": [0, 1], "actions": []},
					{"from": 0.5, "to": 1, "shape": "thrown", "actions": []},
					{"from": 0.5, "to": 1, "shape": "blade", "hand": "off", "part": [0.5, 1], "actions": []}
				]}}
			}""");
		String at = "ucm.animation.slam.hitboxes";
		assertEquals(List.of(at + "[1].to", at + "[2].to", at + "[3].shape", at + "[4].damage", at + "[5].actions", at + "[6].keyframes.0.25",
			at + "[7].hand", at + "[7].part", at + "[7].yaw", at + "[8].hand", at + "[8].part", at + "[9].range", at + "[9].to"),
			scripts.errors().stream().map(LoadError::path).toList(), () -> "errors: " + scripts.errors());
		assertNotNull(scripts.animation(id("slam")), "the animation didn't load");
		assertEquals(2, scripts.animationHitboxes().get(id("slam")).size(), "rows that are fine");

		Map<Where, Animation> spots = new HashMap<>();
		Map<ResourceLocation, JsonElement> sent = Map.of(id("animations/slam"),
			AnimationRows.forClients(scripts.animationFiles().get(id("animations/slam"))));
		Animations.load(sent, new ArrayList<>(), new HashMap<>(), spots);
		List<HitboxRow> rows = HitboxRow.load(sent, spots).get(id("slam"));
		assertEquals(List.of(0, 5, 10), rows.stream().map(HitboxRow::index).toList(), "rows on the client");
		Move.Hit blade = rows.getLast().hit();
		assertEquals("OFF_HAND 0.5 1.0", blade.hand() + " " + blade.from() + " " + blade.to(), "hand and part on the client");
	}

	@Test
	void thrownRows() {
		Scripts scripts = load("animations/slam", """
			{
				"animations": {"animation.slam": {"animation_length": 1, "bones": {}}},
				"ucm": {"animation.slam": {"hitboxes": [
					{"from": 0.5, "shape": "thrown", "range": 9, "actions": []},
					{"from": 0.5, "to": 1, "shape": "thrown", "range": 9, "offset": [0, 0, 0], "yaw": 10, "keyframes": {"0.5": {"range": 3}},
						"hand": "main", "part": [0, 1], "actions": []},
					{"from": 0.5, "shape": "thrown", "actions": []},
					{"from": 0.5, "shape": "thrown", "range": 0.5, "actions": []},
					{"from": 0.5, "to": 1, "shape": "sphere", "range": 3, "speed": 1, "actions": []},
					{"from": 0.5, "shape": "thrown", "range": 9, "speed": 0.8, "pierce": 2, "recall": true, "actions": []}
				]}}
			}""");
		String at = "ucm.animation.slam.hitboxes";
		assertEquals(List.of(at + "[1].hand", at + "[1].keyframes", at + "[1].offset", at + "[1].part", at + "[1].to", at + "[1].yaw",
			at + "[2].range", at + "[3].range", at + "[4].speed"),
			scripts.errors().stream().map(LoadError::path).sorted().toList(), () -> "errors: " + scripts.errors());
		assertEquals(2, scripts.animationHitboxes().get(id("slam")).size(), "rows that are fine");

		Map<Where, Animation> spots = new HashMap<>();
		Map<ResourceLocation, JsonElement> sent = Map.of(id("animations/slam"),
			AnimationRows.forClients(scripts.animationFiles().get(id("animations/slam"))));
		Animations.load(sent, new ArrayList<>(), new HashMap<>(), spots);
		List<HitboxRow> rows = HitboxRow.load(sent, spots).get(id("slam"));
		assertEquals(List.of(0, 5), rows.stream().map(HitboxRow::index).toList(), "rows on the client");
		assertEquals(new Move.Thrown(1.2F, 0.8F, 0, true, false, 40, 0), rows.getFirst().hit().thrown(), "defaults of move files");
		assertEquals(new Move.Thrown(0.8F, 0.8F, 2, true, true, 40, 0), rows.getLast().hit().thrown());
		assertEquals(9, rows.getFirst().hit().area().range());
	}

	@Test
	void windowAndTicksRowErrors() {
		Scripts scripts = load("animations/slam", """
			{
				"animations": {"animation.slam": {"animation_length": 1, "bones": {}}, "animation.wave": {"animation_length": 1, "bones": {}}},
				"ucm": {
					"animation.slam": {
						"windows": {
							"combo": {"from": 0.4},
							"cancel": {"from": 0.5, "early": true},
							"parry": {"from": 0, "to": 0.2},
							"block": {"from": 0.5, "to": 1, "linger": 72000},
							"list": [],
							"Big Hit": {"from": 0.4},
							"outside": {"from": 1.5},
							"no_from": {"to": 0.5},
							"backwards": {"from": 0.5, "to": 0.5},
							"at_the_end": {"from": 1},
							"cut_off": {"from": 0.2, "to": 0.5, "linger": 5},
							"half": {"from": 0.2, "linger": 2.5},
							"forever": {"from": 0.2, "linger": 72001},
							"soon": {"from": 0.2, "early": 1},
							"typo": {"from": 0.2, "lingers": 5}
						},
						"ticks": [
							{"from": 0.1, "to": 0.4, "actions": [{"type": "stop_animation", "of": "$this"}]},
							{"from": 0.5, "to": 0.5, "actions": []},
							{"from": 0.5, "to": 1.5, "actions": []},
							{"from": 0.5, "to": 1},
							{"from": 0.5, "to": 1, "every": 2, "actions": []},
							{"from": 0.5, "to": 1, "actions": [{"type": "stop_animation", "of": "$target"}]},
							[]
						],
						"hitboxes": {"from": 0.5, "to": 1, "shape": "sphere", "range": 3, "actions": []}
					},
					"animation.wave": {"windows": [], "ticks": {"from": 0.5, "to": 1, "actions": []}}
				}
			}""");
		String windows = "ucm.animation.slam.windows.", ticks = "ucm.animation.slam.ticks";
		assertEquals(List.of(ticks + "[1].to", ticks + "[2].to", ticks + "[3].actions", ticks + "[4].every", ticks + "[5].actions[0].of", ticks + "[6]",
			windows + "Big Hit", windows + "at_the_end.from", windows + "backwards.to", windows + "cut_off.linger", windows + "forever.linger",
				windows + "half.linger", windows + "list",
			windows + "no_from.from", windows + "outside.from", windows + "soon.early", windows + "typo.lingers", "ucm.animation.wave.windows"),
			scripts.errors().stream().map(LoadError::path).sorted().toList(), () -> "errors: " + scripts.errors());
		assertNotNull(scripts.animation(id("slam")), "the animation didn't load");
		assertEquals(1, scripts.animationHitboxes().get(id("slam")).size(), "the hitbox next to them");
		assertEquals(1, scripts.animationTicks().get(id("slam")).size(), "ticks rows that are fine");
		assertEquals(1, scripts.animationTicks().get(id("wave")).size(), "one row without a list");
		List<AnimationWindow> fine = List.of(new AnimationWindow("combo", 0.4F, 1, 10, false), new AnimationWindow("cancel", 0.5F, 1, 0, true),
			new AnimationWindow("parry", 0, 0.2F, 0, false), new AnimationWindow("block", 0.5F, 1, 72000, false));
		assertEquals(fine, scripts.animationWindows().get(id("slam")), "windows that are fine");

		Map<Where, Animation> spots = new HashMap<>();
		Map<ResourceLocation, JsonElement> sent = Map.of(id("animations/slam"),
			AnimationRows.forClients(scripts.animationFiles().get(id("animations/slam"))));
		Animations.load(sent, new ArrayList<>(), new HashMap<>(), spots);
		assertEquals(fine, AnimationWindow.load(sent, spots).get(id("slam")), "windows on the client");
	}

	@Test
	void stopSkipAndCarryRowErrors() {
		Scripts scripts = load("animations/slam", """
			{
				"animations": {"animation.slam": {"animation_length": 1, "bones": {}}, "animation.wave": {"animation_length": 1, "bones": {}},
					"animation.jab": {"animation_length": 1, "bones": {}}},
				"ucm": {
					"animation.slam": {
						"stops": [
							{"from": 0.5, "input": "use"},
							{"from": 0.5, "input": "hold"},
							{"from": 0.5},
							{"input": "use"},
							{"from": 1, "input": "use"},
							{"from": 0.5, "to": 0.5, "input": "use"},
							{"from": 0.5, "to": 1.5, "input": "use"},
							{"from": 0.5, "input": "use", "when": "land"},
							[],
							{"from": 0, "to": 0.4, "input": "key_4"}
						],
						"skips": [
							{"from": 0.2, "to": 0.8, "when": "air"},
							{"from": 0.2, "to": 0.8},
							{"from": 0.2, "when": "land"},
							{"from": 0.8, "to": 0.2, "when": "land"},
							{"from": 1.2, "to": 0.8, "when": "land"},
							{"from": 0.2, "to": 0.8, "when": "land", "input": "use"},
							"land",
							{"from": 0.2, "to": 0.8, "when": "land"}
						],
						"carry": [
							{"from": 0.3},
							{"from": 0.6, "to": 0.3},
							{"from": 0.3, "to": 2},
							{"from": 0.3, "to": 0.6, "when": "land"},
							3,
							{"from": 0.3, "to": 0.6}
						],
						"windows": {"combo": {"from": 0.4}},
						"hitboxes": {"from": 0.5, "to": 1, "shape": "sphere", "range": 3, "actions": []}
					},
					"animation.wave": {"stops": {"from": 0.2, "input": "click"}, "skips": {"from": 0, "to": 1, "when": "land"},
						"carry": {"from": 0, "to": 1}},
					"animation.jab": {"stops": 1, "skips": {"from": 0, "to": 1, "when": 1}, "carry": "all"}
				}
			}""");
		String jab = "ucm.animation.jab.", stops = "ucm.animation.slam.stops", skips = "ucm.animation.slam.skips", carry = "ucm.animation.slam.carry";
		assertEquals(List.of(jab + "carry", jab + "skips.when", jab + "stops", carry + "[0].to", carry + "[1].to", carry + "[2].to",
			carry + "[3].when", carry + "[4]",
			skips + "[0].when", skips + "[1].when", skips + "[2].to", skips + "[3].to", skips + "[4].from", skips + "[5].input", skips + "[6]",
			stops + "[1].input", stops + "[2].input", stops + "[3].from", stops + "[4].from", stops + "[5].to", stops + "[6].to", stops + "[7].when",
				stops + "[8]"),
			scripts.errors().stream().map(LoadError::path).sorted().toList(), () -> "errors: " + scripts.errors());
		assertNotNull(scripts.animation(id("jab")), "the animation didn't load");
		assertEquals(List.of(new AnimationStop(0, 0.5F, 1, Move.Trigger.USE), new AnimationStop(9, 0, 0.4F, Move.Trigger.KEY_4)),
			scripts.animationStops().get(id("slam")), "stops rows that are fine");
		assertEquals(List.of(new AnimationSkip(7, 0.2F, 0.8F, AnimationSkip.When.LAND)), scripts.animationSkips().get(id("slam")), "skips rows that are fine");
		assertEquals(List.of(new AnimationCarry(0.3F, 0.6F)), scripts.animationCarries().get(id("slam")), "carry rows that are fine");
		assertEquals(List.of(new AnimationStop(0, 0.2F, 1, Move.Trigger.CLICK)), scripts.animationStops().get(id("wave")), "one row without a list");
		assertEquals(1, scripts.animationWindows().get(id("slam")).size(), "the window next to them");
		assertEquals(1, scripts.animationHitboxes().get(id("slam")).size(), "the hitbox next to them");

		Map<Where, Animation> spots = new HashMap<>();
		Map<ResourceLocation, JsonElement> sent = Map.of(id("animations/slam"),
			AnimationRows.forClients(scripts.animationFiles().get(id("animations/slam"))));
		Animations.load(sent, new ArrayList<>(), new HashMap<>(), spots);
		assertEquals(scripts.animationStops(), AnimationStop.load(sent, spots), "stops rows on the client");
		assertEquals(scripts.animationSkips(), AnimationSkip.load(sent, spots), "skips rows on the client");
		assertEquals(scripts.animationCarries(), AnimationCarry.load(sent, spots), "carry rows on the client");
	}

	@Test
	void skipTriggers() {
		Scripts scripts = load("animations/slam", """
			{
				"format_version": "1.8.0",
				"animations": {"animation.slam": {"animation_length": 1, "bones": {}}},
				"ucm": {"animation.slam": {"values": {"ready": false}, "skips": [
					{"from": 0, "to": 1, "when": "hit"},
					{"from": 0, "to": 1, "when": "wall"},
					{"from": 0, "to": 1, "when": "release"},
					{"from": 0, "to": 1, "when": "$ready"},
					{"from": 0, "to": 1, "when": {"type": "get", "property": "is_sprinting", "of": "$this"}},
					{"from": 0, "to": 1, "when": "block"},
					{"from": 0, "to": 1, "when": 3},
					{"from": 0, "to": 1, "when": {"type": "nothing_like_it"}},
					{"from": 0, "to": 1, "when": "$missing"}
				]}}
			}""");
		String skips = "ucm.animation.slam.skips";
		assertEquals(List.of(skips + "[5].when", skips + "[6].when", skips + "[7].when", skips + "[8].when"),
			scripts.errors().stream().map(error -> error.path().replaceAll("(when).*", "$1")).sorted().toList(), () -> "errors: " + scripts.errors());
		assertEquals(List.of(AnimationSkip.When.HIT, AnimationSkip.When.WALL, AnimationSkip.When.RELEASE, AnimationSkip.When.BLOCK, AnimationSkip.When.BLOCK,
			AnimationSkip.When.BLOCK, AnimationSkip.When.BLOCK), scripts.animationSkips().get(id("slam")).stream().map(AnimationSkip::when).toList());
		assertEquals(2, scripts.skipConditions().get(id("slam")).size(), "conditions that work");

		Map<Where, Animation> spots = new HashMap<>();
		JsonElement client = AnimationRows.forClients(scripts.animationFiles().get(id("animations/slam")));
		assertFalse(client.toString().contains("is_sprinting"), "a condition was sent");
		Animations.load(Map.of(id("animations/slam"), client), new ArrayList<>(), new HashMap<>(), spots);
		assertEquals(scripts.animationSkips(), AnimationSkip.load(Map.of(id("animations/slam"), client), spots), "skips rows on the client");
	}

	@Test
	void animationValueErrors() {
		Scripts scripts = load("animations/slam", """
			{
				"animations": {"animation.slam": {"animation_length": 1, "bones": {}}, "animation.wave": {"animation_length": 1, "bones": {}},
					"animation.jab": {"animation_length": 1, "bones": {}}},
				"ucm": {
					"animation.slam": {
						"values": {"damage": 1.5, "word": "hey", "loud": true, "Big Hit": 1, "this": 1, "level": 1, "target": 1, "list": [1],
							"copy": "$damage"},
						"events": {"0.5": [{"type": "let", "name": "twice", "value": {"type": "multiply", "a": "$damage", "b": 2}}],
							"0.6": [{"type": "let", "name": "x", "value": "$list"}]},
						"hitboxes": {"from": 0.5, "to": 1, "shape": "sphere", "range": 3,
							"actions": [{"type": "if", "condition": "$loud",
							"then": [{"type": "stop_animation", "of": "$target", "animation": "$word"}]}]}
					},
					"animation.wave": {"events": {"0.5": [{"type": "let", "name": "x", "value": "$damage"}]}},
					"animation.jab": {"values": [1]}
				}
			}""");
		String at = "ucm.animation.slam.values.";
		assertEquals(List.of("ucm.animation.jab.values", at + "Big Hit", at + "copy", at + "level", at + "list", at + "target", at + "this",
			"ucm.animation.wave.events.0.5[0].value"),
			scripts.errors().stream().map(LoadError::path).sorted().toList(), () -> "errors: " + scripts.errors());
		assertEquals(1, scripts.animationEvents().get(id("slam")).size(), "events that are fine");
		assertEquals(1, scripts.animationHitboxes().get(id("slam")).size(), "rows that are fine");
	}

	@Test
	void clientsGetRowsWithoutActions() {
		String animations = """
			"animations": {"animation.slam": {"animation_length": 1, "bones": {}}, "animation.wave": {"animation_length": 1, "bones": {}}}""";
		JsonElement file = JsonParser.parseString("""
			{%s, "ucm": {
				"animation.slam": {
					"values": {"damage": 2, "word": "hey", "list": [1]},
					"events": {"0.5": [{"type": "stop_animation", "of": "$this"}]},
					"hitboxes": [{"from": 0.25, "to": 0.4, "shape": "arc", "range": 3, "keyframes": {"0.25": {"yaw": -60}}, "target": "victim",
						"actions": [{"type": "stop_animation", "of": "$victim"}]},
						{"from": 0.5, "to": 0.6, "shape": "sphere", "range": 2, "action": [{"type": "stop_animation", "of": "$target"}]},
						[{"actions": [{"type": "stop_animation", "of": "$target"}]}]],
					"movement": [{"from": 0.2, "to": 0.5, "keyframes": {"0.5": [2, 0, 0]}}, {"from": 0.6, "to": 0.8, "impulses": [0, 0, 1]}],
					"windows": {"combo": {"from": 0.4, "linger": 5, "early": true}, "parry": {"from": 0, "to": 0.2},
						"typo": {"from": 0.2, "actions": [{"type": "stop_animation", "of": "$this"}]}, "list": []},
					"stops": [{"from": 0.5, "input": "use"}, {"from": 0.2, "input": "click", "actions": [{"type": "stop_animation", "of": "$this"}]}, 5],
					"skips": {"from": 0.3, "to": 0.8, "when": "land"},
					"carry": [{"from": 0.3, "to": 0.6}, {"from": 0.7, "to": 0.9, "target": "victim"}],
					"ticks": [{"from": 0.1, "to": 0.4, "actions": [{"type": "stop_animation", "of": "$this"}]}]
				},
				"animation.wave": {"ticks": {"from": 0.1, "to": 0.4, "actions": []}, "events": {"0.5": [{"type": "stop_animation", "of": "$this"}]}}
			}}""".formatted(animations));
		JsonElement expected = JsonParser.parseString("""
			{%s, "ucm": {
				"animation.slam": {
					"values": {"damage": 2},
					"hitboxes": [{"from": 0.25, "to": 0.4, "shape": "arc", "range": 3, "keyframes": {"0.25": {"yaw": -60}}},
						{}, {}],
					"movement": [{"from": 0.2, "to": 0.5, "keyframes": {"0.5": [2, 0, 0]}}, {}],
					"windows": {"combo": {"from": 0.4, "linger": 5, "early": true}, "parry": {"from": 0, "to": 0.2}},
					"stops": [{"from": 0.5, "input": "use"}, {}, {}],
					"skips": {"from": 0.3, "to": 0.8, "when": "land"},
					"carry": [{"from": 0.3, "to": 0.6}, {}]
				}
			}}""".formatted(animations));
		JsonElement before = file.deepCopy();
		assertEquals(expected, AnimationRows.forClients(file));
		assertEquals(before, file, "the server's own copy");
	}

	@Test
	void hitboxErrors() {
		Scripts scripts = load("functions/broken", """
			{"params": {"e": "living", "shape": "string"}, "body": [
				{"type": "hitbox", "of": "$e", "shape": "cone", "range": 2, "actions": []},
				{"type": "hitbox", "of": "$e", "shape": "$shape", "range": 2, "actions": []},
				{"type": "hitbox", "of": "$e", "shape": "sphere", "actions": []},
				{"type": "hitbox", "of": "$e", "shape": "arc", "actions": []},
				{"type": "hitbox", "of": "$e", "shape": "box", "actions": []},
				{"type": "hitbox", "of": "$e", "shape": "sphere", "range": 2, "size": {"type": "vec3", "x": 1}, "actions": []},
				{"type": "hitbox", "of": "$e", "shape": "box", "size": {"type": "vec3", "x": 1}, "angle": 90, "actions": []},
				{"type": "hitbox", "of": "$e", "shape": "box", "size": {"type": "vec3", "x": 1}, "range": 2, "actions": []}
			]}""");
		assertEquals(List.of("body[0].shape", "body[1].shape", "body[2].range", "body[3].range", "body[4].size", "body[5].size", "body[6].angle",
			"body[7].range"),
			scripts.errors().stream().map(LoadError::path).toList(), () -> "errors: " + scripts.errors());
	}
}
