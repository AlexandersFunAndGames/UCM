package com.alexander.ucm;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.PlayRows;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.anim.RowKeys.Place;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.editor.anim.Rows.Kind;
import com.alexander.ucm.editor.anim.Rows.Spot;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RowsTests {
	private static final ResourceLocation FILE = ResourceLocation.parse("ucmtest:animations/slam");

	private static Rows open(String json) {
		return new Rows(FILE, "animation.slam", JsonParser.parseString(json).getAsJsonObject(), 1);
	}

	private static List<String> heard(Rows rows, Animation.Loop loop, double from, double to) {
		return rows.sounds(loop, from, to).stream().map(sound -> sound.sound().getPath() + " " + sound.volume() + " " + sound.pitch()).toList();
	}

	@Test
	void previewEffects() {
		Rows rows = open("""
			{"effects": [{"time": 0.5, "effect": "mypack:a", "values": {"power": 2, "big": true}}, {"time": 0.75, "effect": ""}],
			"events": {"0.5": [{"type": "play_effect", "effect": "mypack:b", "at": "$this", "values": {"power": "$charge"}},
				{"type": "play_effect", "effect": "mypack:elsewhere", "at": "$target"},
				{"type": "if", "condition": true, "then": [{"type": "play_effect", "effect": "mypack:inside", "at": "$this"}]}]}}""");
		assertEquals(List.of("mypack:a {power=2.0, big=1.0}", "mypack:b {}"),
			rows.effects(Animation.Loop.ONCE, 0.45, 0.5).stream().map(effect -> effect.effect() + " " + effect.values()).toList());
		assertEquals(List.of(), rows.effects(Animation.Loop.ONCE, 0.5, 1));
	}

	@Test
	void previewSounds() {
		Rows rows = open("""
			{"events": {
				"0.0": [{"type": "play_sound", "sound": "minecraft:a", "at": "$this"}],
				"0.5": [{"type": "play_sound", "sound": "minecraft:b", "volume": 0.5, "pitch": 2, "at": "$this"},
					{"type": "if", "condition": true, "then": [{"type": "play_sound", "sound": "minecraft:inside", "at": "$this"}]},
					{"type": "play_sound", "at": "$this"},
					{"type": "play_sound", "sound": "", "at": "$this"},
					{"type": "play_sound", "sound": null, "at": "$this"},
					{"type": "play_sound", "sound": "$sound", "at": "$this"},
					{"type": "play_sound", "sound": "minecraft:c", "volume": null, "at": "$this"},
					{"type": "play_sound", "sound": "minecraft:c", "volume": "", "at": "$this"},
					{"type": "play_sound", "sound": "minecraft:c", "pitch": "$pitch", "at": "$this"},
					{"type": "play_sound", "sound": "minecraft:c", "pitch": {"type": "random"}, "at": "$this"}],
				"1.0": {"type": "play_sound", "sound": "minecraft:d", "at": "$this"}
			}}""");
		assertEquals(List.of("b 0.5 2.0"), heard(rows, Animation.Loop.ONCE, 0.4, 0.6));
		assertEquals(List.of("b 0.5 2.0", "d 1.0 1.0"), heard(rows, Animation.Loop.ONCE, 0.4, 1.2));
		assertEquals(List.of(), heard(rows, Animation.Loop.ONCE, 0.5, 0.5));
		assertEquals(List.of("d 1.0 1.0", "a 1.0 1.0"), heard(rows, Animation.Loop.LOOP, 0.9, 1.1));
		assertEquals(List.of("a 1.0 1.0"), heard(rows, Animation.Loop.ONCE, -0.001, 0.1));
	}

	private static void assertJson(String expected, Rows rows) {
		assertEquals(JsonParser.parseString(expected), rows.json());
	}

	private static Scripts load(Rows rows) {
		JsonObject file = JsonParser.parseString("{\"animations\": {\"animation.slam\": {\"animation_length\": 1, \"bones\": {}}}, \"ucm\": {}}").getAsJsonObject();
		file.getAsJsonObject("ucm").add("animation.slam", rows.json());
		return Scripts.load(Map.<ResourceLocation, JsonElement>of(FILE, file), Side.SERVER, null);
	}

	private static void assertLoads(Rows rows, String when) {
		assertEquals(List.of(), load(rows).errors(), when);
	}

	@Test
	void cameraListSurvivesEdits() {
		String camera = "[{\"time\": 0.5, \"roll\": 10, \"easing\": \"easeInQuad\"}, {\"time\": 1, \"yaw\": -4}]";
		Rows rows = open("{\"camera\": " + camera + "}");
		rows.add(Kind.EVENTS, 0.5F);
		assertEquals(JsonParser.parseString(camera), rows.json().get("camera"));
		assertLoads(rows, "with a camera list");
	}

	@Test
	void keyframesFollowTheirRow() {
		String json = """
			{"hitboxes": [{"from": 0.2, "to": 0.4, "keyframes": {"0.2": {"yaw": -60}, "0.25": {"yaw": 0}, "0.4": {"yaw": 60}}}]}""";
		Rows rows = open(json);
		Spot hitbox = new Spot(Kind.HITBOXES, "0");
		rows.move(hitbox, 0.309F, false);
		assertJson("""
			{"hitboxes": [{"from": 0.3, "to": 0.5, "keyframes": {"0.3": {"yaw": -60}, "0.35": {"yaw": 0}, "0.5": {"yaw": 60}}}]}""", rows);
		rows.move(hitbox, 5, false);
		assertJson("""
			{"hitboxes": [{"from": 0.8, "to": 1, "keyframes": {"0.8": {"yaw": -60}, "0.85": {"yaw": 0}, "1": {"yaw": 60}}}]}""", rows);
		rows.moveStart(hitbox, 0.6F, false);
		assertJson("""
			{"hitboxes": [{"from": 0.6, "to": 1, "keyframes": {"0.6": {"yaw": -60}, "0.7": {"yaw": 0}, "1": {"yaw": 60}}}]}""", rows);
		rows.moveEnd(hitbox, 0.7123F, true);
		assertEquals(0.712F, rows.row(hitbox).to(), "shift is free");
		for (int i = 0; i < 3; i++) rows.undo();
		assertEquals(0.3F, rows.row(hitbox).from());
		rows.undo();

		rows.startDrag();
		rows.moveEnd(hitbox, 0, false);
		assertEquals(0.225F, rows.row(hitbox).to(), "shortest a row gets");
		rows.moveEnd(hitbox, 0.6F, false);
		rows.endDrag();
		assertJson("""
			{"hitboxes": [{"from": 0.2, "to": 0.6, "keyframes": {"0.2": {"yaw": -60}, "0.3": {"yaw": 0}, "0.6": {"yaw": 60}}}]}""", rows);
		rows.undo();
		assertJson(json, rows);
		assertFalse(rows.canUndo());
	}

	@Test
	void squeezedKeyframesStayApart() {
		String keys = "\"keyframes\": {\"0.501\": [1, 0, 0], \"1.499\": [2, 0, 0], \"1.5\": [3, 0, 0]}";
		Rows rows = new Rows(FILE, "animation.slam", JsonParser.parseString("{\"movement\": {\"from\": 0.5, \"to\": 1.5, " + keys
			+ "}}").getAsJsonObject(), 2);
		Spot movement = new Spot(Kind.MOVEMENT, "0");
		rows.moveEnd(movement, 0.525F, true);
		assertEquals(JsonParser.parseString("{\"0.5001\": [1, 0, 0], \"0.5249\": [2, 0, 0], \"0.525\": [3, 0, 0]}"), rows.get(movement, "keyframes"));
		assertLoads(rows, "as short as it gets");
	}

	@Test
	void rowsKeepOutOfEachOthersWay() {
		Rows rows = open("""
			{"events": {"0.2": [], "0.5": ["a"]}, "movement": [{"from": 0.1, "to": 0.3}, {"from": 0.7, "to": 0.9}, {"from": 0.4, "to": 0.5}],
				"windows": {"combo": {"from": 0.4, "linger": 5}}}""");
		Spot middle = new Spot(Kind.MOVEMENT, "2"), combo = new Spot(Kind.WINDOWS, "combo");
		rows.move(middle, 0.9F, false);
		assertEquals(0.6F, rows.row(middle).from(), "stops at the next one");
		rows.moveStart(middle, 0, false);
		assertEquals(0.3F, rows.row(middle).from(), "stops at the one before");
		rows.moveEnd(middle, 1, false);
		assertEquals(0.7F, rows.row(middle).to(), "its end stops too");
		assertEquals(0.95F, rows.row(rows.add(Kind.MOVEMENT, 0.95F)).from(), "the free stretch at the end");
		assertNull(rows.add(Kind.MOVEMENT, 0.95F), "no room left");

		rows.moveEnd(combo, 0.8F, false);
		assertEquals("{\"from\":0.4,\"to\":0.8}", rows.json().getAsJsonObject("windows").get("combo").toString());
		rows.moveEnd(combo, 1, false);
		assertEquals("{\"from\":0.4}", rows.json().getAsJsonObject("windows").get("combo").toString());

		Spot moved = rows.move(new Spot(Kind.EVENTS, "0.2"), 0.5F, false);
		assertEquals("0.475", moved.at(), "next to the one that's there");
		assertEquals(JsonParser.parseString("{\"0.475\": [], \"0.5\": [\"a\"]}"), rows.json().get("events"));

		Spot last = new Spot(Kind.HITBOXES, "0");
		Rows odd = new Rows(FILE, "animation.slam", JsonParser.parseString("{\"hitboxes\": [{\"from\": 0.2, \"to\": 0.41667}]}").getAsJsonObject(),
			0.41667F);
		odd.moveStart(last, 0.1F, false);
		assertEquals(0.4166F, odd.row(last).to(), "not rounded past the end");
	}

	@Test
	void editsLeaveTheRestAlone() {
		String json = """
			{"evnts": {"0.1": []}, "ticks": [5, {"from": "x", "acts": []}, {"from": 0.5, "to": 0.6, "note": "mine"}],
				"stops": {"from": 0.5, "input": "use", "note": 1}, "values": {"damage": 2}}""";
		Rows rows = open(json);
		assertEquals(List.of(new Spot(Kind.TICKS, "2"), new Spot(Kind.STOPS, "0")), rows.rows().stream().map(Rows.Row::spot).toList());
		rows.move(new Spot(Kind.TICKS, "2"), 0.1F, false);
		Spot copy = rows.duplicate(new Spot(Kind.STOPS, "0"));
		rows.moveEnd(copy, 0.7F, false);
		String edited = """
			{"evnts": {"0.1": []}, "ticks": [5, {"from": "x", "acts": []}, {"from": 0.1, "to": 0.2, "note": "mine"}],
				"stops": [{"from": 0.5, "input": "use", "note": 1}, {"from": 0.5, "to": 0.7, "input": "use", "note": 1}], "values": {"damage": 2}}""";
		assertJson(edited, rows);
		rows.remove(copy);
		rows.remove(new Spot(Kind.STOPS, "0"));
		assertFalse(rows.json().has("stops"), "nothing left of it");
		while (rows.canUndo()) rows.undo();
		assertJson(json, rows);
		assertFalse(rows.dirty());
		assertEquals("windup_2", open("{\"windows\": {\"windup\": {\"from\": 0.5}}}").duplicate(new Spot(Kind.WINDOWS, "windup")).at(),
			"the next attack can start in combo");
	}

	@Test
	void undoGoesBackInTheOrderOfTheEdits() {
		Rows rows = open("{}"), other = open("{}");
		rows.add(Kind.CARRY, 0);
		other.add(Kind.CARRY, 0);
		rows.add(Kind.SKIPS, 0);
		// the editor undoes in whichever draft has the higher undoAt
		assertTrue(rows.undoAt() > other.undoAt());
		rows.undo();
		assertTrue(other.undoAt() > rows.undoAt(), "the other draft's edit came after this one's first");
		other.undo();
		assertEquals(0, other.undoAt());
		assertTrue(rows.undoAt() > 0);
		rows.undo();

		assertTrue(rows.redoAt() > other.redoAt());
		rows.redo();
		assertTrue(other.redoAt() > rows.redoAt(), "this one's second edit came after the other draft's");
		other.redo();
		assertEquals(0, other.redoAt());
		rows.redo();
		assertTrue(rows.undoAt() > other.undoAt(), "and the same way back again");
	}

	@Test
	void effectAndContactRows() {
		Rows rows = open("""
			{"effects": [{"time": 0.2, "effect": "slash", "mine": [1]}, {"time": 0.6, "effect": "mypack:dust", "values": {"power": 2}}],
				"contacts": [{"from": 0.2, "to": 0.45, "effect": "sparks", "hand": "off", "mine": true}]}""");
		Spot slash = new Spot(Kind.EFFECTS, "0"), dust = new Spot(Kind.EFFECTS, "1"), sparks = new Spot(Kind.CONTACTS, "0");
		assertEquals(List.of(new Rows.Row(slash, 0.2F, 0.2F, true, List.of(), "slash"), new Rows.Row(dust, 0.6F, 0.6F, true, List.of(), "mypack:dust"),
			new Rows.Row(sparks, 0.2F, 0.45F, false, List.of(), "sparks")), rows.rows());

		rows.move(slash, 0.4F, false);
		rows.moveEnd(sparks, 0.7F, false);
		rows.move(sparks, 0.3F, false);
		assertJson("""
			{"effects": [{"time": 0.4, "effect": "slash", "mine": [1]}, {"time": 0.6, "effect": "mypack:dust", "values": {"power": 2}}],
				"contacts": [{"from": 0.3, "to": 0.8, "effect": "sparks", "hand": "off", "mine": true}]}""", rows);

		Spot added = rows.add(Kind.EFFECTS, 0.8F);
		assertEquals(JsonParser.parseString("{\"time\": 0.8, \"effect\": \"\"}"), rows.copy(added));
		rows.remove(added);
		rows.remove(sparks);
		assertFalse(rows.json().has("contacts"));
		assertEquals(JsonParser.parseString("{\"time\": 0.6, \"effect\": \"mypack:dust\", \"values\": {\"power\": 2}}"), rows.copy(rows.duplicate(dust)));

		for (int i = 0; i < 8; i++) assertNotNull(rows.add(Kind.CONTACTS, 0.5F), "contact " + i);
		assertEquals(JsonParser.parseString("{\"from\": 0.5, \"to\": 0.75, \"effect\": \"\"}"), rows.copy(sparks));
		assertTrue(rows.full(Kind.CONTACTS));
		assertNull(rows.add(Kind.CONTACTS, 0.5F));
		assertNull(rows.duplicate(sparks));
		assertEquals(8, rows.json().getAsJsonArray("contacts").size());
	}

	@Test
	void onlyTypedObjectsAreBlocks() {
		for (String json : new String[]{"{}", "[1,2]", "null", "2"}) assertFalse(PlayRows.isBlock(JsonParser.parseString(json)), json);
		assertTrue(PlayRows.isBlock(JsonParser.parseString("{\"type\": \"ucm:add\"}")));
	}

	@Test
	void newRowsLoad() {
		for (float time : new float[]{0, 0.5F, 1}) {
			Rows rows = open("{}");
			for (Kind kind : Kind.values()) assertNotNull(rows.add(kind, time), kind + " at " + time);
			assertEquals(Kind.values().length, rows.rows().size());
			Scripts scripts = load(rows);
			// no effect picked yet
			assertEquals(List.of("ucm.animation.slam.contacts[0].effect", "ucm.animation.slam.effects[0].effect"),
				scripts.errors().stream().map(LoadError::path).sorted().toList(), "added at " + time);
			assertEquals(1, scripts.animationHitboxes().size() * scripts.animationEvents().size() * scripts.animationTicks().size(), "rows with actions");
		}
	}

	@Test
	void shapesKeepWhatTheyShare() {
		String json = """
			{"hitboxes": [{"from": 0.2, "to": 0.4, "shape": "arc", "range": 4, "angle": 120, "offset": [0, 1, 0], "allies": true, "note": "mine",
				"keyframes": {"0.2": {"range": 5, "angle": 60, "yaw": -60}, "0.4": {"yaw": 60}},
					"actions": [{"type": "attack", "attacker": "$this", "target": "$target"}]}]}""";
		Spot hitbox = new Spot(Kind.HITBOXES, "0");
		// the server rejects the note, the rest must work with and without it
		for (boolean noted : new boolean[]{true, false}) {
			Rows rows = open(json);
			if (!noted) rows.set(hitbox, "note", null);
			JsonElement actions = rows.actions(hitbox);
			for (Move.Shape shape : List.of(Move.Shape.SPHERE, Move.Shape.ARC, Move.Shape.BOX, Move.Shape.BLADE, Move.Shape.THROWN, Move.Shape.BLADE,
				Move.Shape.SPHERE, Move.Shape.THROWN, Move.Shape.ARC)) {
				assertTrue(rows.shape(hitbox, shape));
				assertFalse(rows.shape(hitbox, shape), "it's that one already");
				List<String> errors = load(rows).errors().stream().map(LoadError::message).toList();
				assertEquals(noted ? 1 : 0, errors.size(), shape + " " + errors);
				assertTrue(errors.stream().allMatch(error -> error.contains("'note'")), shape + " " + errors);
				assertEquals(actions, rows.actions(hitbox));
				assertEquals(noted ? new JsonPrimitive("mine") : null, rows.get(hitbox, "note"));
			}
			while (rows.canUndo()) rows.undo();
			assertJson(json, rows);
		}

		Rows rows = open(json);
		rows.shape(hitbox, Move.Shape.SPHERE);
		assertEquals(4, rows.get(hitbox, "range").getAsInt());
		assertEquals(JsonParser.parseString("{\"0.2\": {\"range\": 5, \"yaw\": -60}, \"0.4\": {\"yaw\": 60}}"), rows.get(hitbox, "keyframes"));
		rows.shape(hitbox, Move.Shape.BOX);
		assertEquals(JsonParser.parseString("[2, 2, 3]"), rows.get(hitbox, "size"));
		rows.shape(hitbox, Move.Shape.THROWN);
		assertEquals(8, rows.get(hitbox, "range").getAsInt());
		assertTrue(rows.row(hitbox).point());
		rows.move(hitbox, 0.9F, false);
		rows.shape(hitbox, Move.Shape.ARC);
		assertEquals(1, rows.row(hitbox).to(), "cut to the end");
		assertEquals(3, rows.get(hitbox, "range").getAsInt(), "not as far as it flew");
		rows.set(hitbox, "range", new JsonPrimitive(0.5F));
		rows.shape(hitbox, Move.Shape.THROWN);
		assertEquals(8, rows.get(hitbox, "range").getAsInt(), "a swing's range is short for a throw");
		rows.set(hitbox, "note", null);
		rows.move(hitbox, 1, false);
		rows.shape(hitbox, Move.Shape.ARC);
		assertLoads(rows, "thrown at the very end");

		Rows odd = open("""
			{"hitboxes": [{"from": 0.2, "to": 0.4, "shape": "arc", "keyframes": {"0.2": 5}}, {"from": 0.2, "to": 0.4, "shape": "arc", "keyframes": 5}]}""");
		for (String at : List.of("0", "1")) {
			Spot spot = new Spot(Kind.HITBOXES, at);
			assertFalse(odd.shape(spot, Move.Shape.BOX));
			assertFalse(odd.keys().set(spot, 0.2F, "yaw", new JsonPrimitive(5)));
			assertFalse(odd.keys().remove(spot, 0.2F));
			assertTrue(Float.isNaN(odd.keys().move(spot, 0.2F, 0.3F, false)));
			assertTrue(Float.isNaN(odd.keys().add(spot, 0.2F)));
		}
		assertFalse(odd.canUndo());
	}

	@Test
	void keyframesStayInTheirRow() {
		Rows rows = open("""
			{"hitboxes": {"from": 0.2, "to": 0.4, "shape": "arc", "range": 3, "angle": 90, "actions": []},
				"movement": {"from": 0.5, "to": 0.7, "keyframes": {"0.7": [1, 0, 0]}}}""");
		Spot hitbox = new Spot(Kind.HITBOXES, "0"), movement = new Spot(Kind.MOVEMENT, "0");
		assertTrue(Float.isNaN(rows.keys().add(hitbox, 0.45F)));
		assertEquals(0.2F, rows.keys().add(hitbox, 0.2F));
		assertTrue(Float.isNaN(rows.keys().add(hitbox, 0.2F)), "there's one");
		assertEquals(0.4F, rows.keys().add(hitbox, 0.40004F), "a playhead at the end of the animation");
		assertTrue(rows.keys().set(hitbox, 0.4002F, "yaw", new JsonPrimitive(60)));
		assertEquals(60, rows.keys().get(hitbox, 0.4F, "yaw").getAsInt());
		assertEquals(30, rows.keys().area(hitbox, 0.3F).yaw(), 0.001F);
		assertEquals(60, rows.keys().area(hitbox, 0.3997F).yaw(), "still on the key");
		assertEquals(0.3F, rows.keys().add(hitbox, 0.3F));
		assertEquals(JsonParser.parseString("{\"range\": 3, \"angle\": 90, \"height\": 0, \"offset\": [0, 0, 0], \"yaw\": 30}"),
			rows.get(hitbox, "keyframes").getAsJsonObject().get("0.3"));
		assertEquals(0.375F, rows.keys().move(hitbox, 0.3F, 0.9F, false), "next to the one at the end");
		assertEquals(0.225F, rows.keys().move(hitbox, 0.375F, 0, false));
		assertEquals(0.313F, rows.keys().move(hitbox, 0.225F, 0.3131F, true));
		assertEquals(List.of(0.2F, 0.313F, 0.4F), rows.row(hitbox).keys());
		assertLoads(rows, "hitbox keyframes");
		assertTrue(rows.keys().remove(hitbox, 0.2F) && rows.keys().remove(hitbox, 0.313F) && rows.keys().remove(hitbox, 0.4F));
		assertNull(rows.get(hitbox, "keyframes"));
		assertEquals(60, rows.get(hitbox, "yaw").getAsInt(), "stays where the last one had it");

		assertEquals(0.5, rows.keys().way(movement, 0.6F).x, 0.001);
		assertTrue(Float.isNaN(rows.keys().add(movement, 0.5F)), "it starts there");
		assertEquals(List.of(Place.OUTSIDE, Place.START, Place.FREE, Place.ON),
			Stream.of(0.45F, 0.5F, 0.6F, 0.7F).map(time -> rows.keys().place(movement, time)).toList());
		assertEquals(0.6F, rows.keys().add(movement, 0.6F));
		rows.keys().set(movement, 0.6F, "to", JsonParser.parseString("[0, 2, 0]"));
		rows.keys().set(movement, 0.7F, "easing", new JsonPrimitive("easeOutQuad"));
		assertEquals(JsonParser.parseString("{\"0.6\": [0, 2, 0], \"0.7\": {\"to\": [1, 0, 0], \"easing\": \"easeOutQuad\"}}"),
			rows.get(movement, "keyframes"));
		assertEquals(JsonParser.parseString("[0, 2, 0]"), rows.keys().get(movement, 0.6F, "to"));
		assertEquals(0.525F, rows.keys().move(movement, 0.6F, 0, false));
		assertLoads(rows, "movement keyframes");
		assertTrue(rows.push(movement));
		assertFalse(rows.push(movement));
		assertNull(rows.get(movement, "keyframes"));
		assertTrue(Float.isNaN(rows.keys().add(movement, 0.6F)), "a push has none");
		assertLoads(rows, "one push");
		assertTrue(rows.keyframes(movement));
		assertFalse(rows.keyframes(movement));
		assertEquals(JsonParser.parseString("{\"0.7\": [1, 0, 0]}"), rows.get(movement, "keyframes"));
		assertNull(rows.get(movement, "impulse"));
		assertLoads(rows, "back to keyframes");
		assertTrue(rows.keys().remove(movement, 0.7F));
		assertLoads(rows, "no keyframe left");

		Rows odd = open("""
			{"hitboxes": {"from": 0.33333, "to": 0.66667, "shape": "sphere", "range": 3, "actions": []},
				"movement": {"from": 0.33333, "to": 0.66667, "impulse": [1, 0, 0]}}""");
		assertEquals(0.3334F, odd.keys().add(hitbox, 0.33333F));
		assertEquals(0.6666F, odd.keys().add(hitbox, 0.66667F));
		odd.keyframes(movement);
		assertLoads(odd, "ends with more digits");
		while (odd.canUndo()) odd.undo();
		assertFalse(odd.dirty());
	}

	@Test
	void renamedWindowsKeepTheirKeys() {
		Rows rows = open("{\"windows\": {\"combo\": {\"from\": 0.4, \"linger\": 5, \"early\": true}, \"heavy\": {\"from\": 0.5}}}");
		Spot combo = new Spot(Kind.WINDOWS, "combo");
		for (String name : List.of("heavy", "Combo", "two words", "")) assertNull(rows.rename(combo, name), name);
		assertFalse(rows.canUndo());
		Spot finisher = rows.rename(combo, "finisher");
		assertEquals(new Spot(Kind.WINDOWS, "finisher"), finisher);
		assertEquals("{\"finisher\":{\"from\":0.4,\"linger\":5,\"early\":true},\"heavy\":{\"from\":0.5}}", rows.json().get("windows").toString(),
			"in the same place");
		assertLoads(rows, "renamed");
		rows.moveEnd(finisher, 0.8123F, true);
		assertEquals("{\"from\":0.4,\"early\":true,\"to\":0.812}", rows.json().getAsJsonObject("windows").get("finisher").toString());
		assertLoads(rows, "pulled in");
		rows.set(finisher, "early", null);
		assertNull(rows.get(finisher, "early"));
		assertEquals(0.4F, rows.get(finisher, "from").getAsFloat());
	}

	@Test
	void valuesAndTarget() {
		String json = """
			{"hitboxes": [{"from": 0.2, "to": 0.4, "shape": "sphere", "range": 3, "actions": [
				{"type": "if", "condition": {"type": "greater", "a": {"type": "get", "property": "health", "of": "$target"}, "b": 1},
					"then": [{"type": "attack", "attacker": "$this", "target": "$target"}]},
				{"type": "let", "name": "said", "value": "target", "meta": {"comment": "$target"}},
					{"type": "let", "name": "more", "value": "$$target"}, {"type": "let", "name": "on", "value": "$level"},
				{"type": "if", "condition": true, "then": [{"type": "let", "name": "again", "value": "$on"}]}]}]}""";
		Rows rows = open(json);
		Spot hitbox = new Spot(Kind.HITBOXES, "0");
		assertNull(rows.value("power", new JsonPrimitive(1.5)));
		assertNull(rows.value("angry", new JsonPrimitive(true)));
		assertNull(rows.value("power", new JsonPrimitive("a lot")));
		assertEquals(JsonParser.parseString("{\"power\": \"a lot\", \"angry\": true}"), rows.json().get("values"));
		assertLoads(rows, "values");
		for (String name : List.of("Big Hit", "this", "level", "target", "type", "on", "again", ""))
			assertNotNull(rows.value(name, new JsonPrimitive(1)), name);
		assertNotNull(rows.value("copy", new JsonPrimitive("$power")), "a value can't read another one");
		for (String name : List.of("Big Hit", "this", "level", "power", "on", "again", "")) assertFalse(rows.target(hitbox, name), name);
		assertEquals(JsonParser.parseString("{\"power\": \"a lot\", \"angry\": true}"), rows.json().get("values"));
		rows.undo();
		assertEquals(1.5, rows.values().get("power").getAsDouble(), "one step each, none for the refused ones");
		rows.removeValue("power");
		rows.removeValue("angry");
		assertJson(json, rows);
		rows.undo();
		assertEquals(Map.of("angry", new JsonPrimitive(true)), rows.values());

		assertTrue(rows.target(hitbox, "victim"));
		JsonObject renamed = JsonParser.parseString(json.replace("\"of\": \"$target", "\"of\": \"$victim").replace("\"target\": \"$target",
			"\"target\": \"$victim")).getAsJsonObject().getAsJsonArray("hitboxes").get(0).getAsJsonObject();
		renamed.addProperty("target", "victim");
		assertEquals(renamed, rows.copy(hitbox));
		assertEquals("victim", rows.target(hitbox));
		assertLoads(rows, "renamed target");
		assertNotNull(rows.value("victim", new JsonPrimitive(1)));
		assertTrue(rows.target(hitbox, "target"));
		assertEquals(JsonParser.parseString(json).getAsJsonObject().get("hitboxes"), rows.json().get("hitboxes"), "the default isn't written");
		rows.undo();
		assertEquals(renamed, rows.copy(hitbox));
		rows.undo();
		// the panel sets the target while typing, "on" is a script variable and gets rejected
		rows.startDrag();
		for (String typed : List.of("o", "on", "one", "on", "o", "vic", "victim")) assertEquals(!typed.equals("on"), rows.target(hitbox, typed), typed);
		rows.endDrag();
		assertEquals(renamed, rows.copy(hitbox));

		Rows broken = open("{\"values\": [1]}");
		assertNotNull(broken.value("power", new JsonPrimitive(1)));
		assertFalse(broken.canUndo());
	}

	@Test
	void blocksKeepTheirOwnNames() {
		// @ is the row's target variable
		String json = """
			{"hitboxes": [{"from": 0.2, "to": 0.4, "shape": "sphere", "range": 3, "actions": [
				{"type": "hitbox", "of": "@", "shape": "sphere", "range": 2,
					"actions": [{"type": "if", "condition": true, "then": [{"type": "attack", "attacker": "$this", "target": "$target"}]}]},
				{"type": "hitbox", "of": "@", "shape": "sphere", "range": 2, "target": "other",
					"actions": [{"type": "attack", "attacker": "$other", "target": "@"}]},
				{"type": "if", "condition": true, "then": [{"type": "attack", "attacker": "$this", "target": "@"},
					{"type": "let", "name": "target", "value": "@"}, {"type": "attack", "attacker": "$this", "target": "$target"}]},
				{"type": "attack", "attacker": "$this", "target": "@"},
				{"type": "let", "name": "near", "value": {"type": "nearby", "at": "@", "radius": 3, "where": {"type": "exists", "value": "$entity"}}},
				{"type": "let", "name": "kept", "value": {"type": "list_filter", "element": "target", "list": "$near",
					"condition": {"type": "exists", "value": "$target"}}}]}],
			"ticks": [{"from": 0, "to": 0.2, "actions": [{"type": "repeat", "count": 2, "index": "power",
				"do": [{"type": "let", "name": "twice", "value": "$power"}]}]}],
			"values": {"power": 1}}""";
		Rows rows = open(json.replace("@", "$target"));
		Spot hitbox = new Spot(Kind.HITBOXES, "0");
		assertLoads(rows, "before");
		assertFalse(rows.target(hitbox, "other"));
		assertTrue(rows.target(hitbox, "twice"), "only another row has that one");
		rows.undo();
		assertNotNull(rows.value("other", new JsonPrimitive(1)));
		assertNotNull(rows.value("twice", new JsonPrimitive(1)));
		assertNull(rows.value("power", new JsonPrimitive(2)), "it's in there already");
		rows.undo();

		rows.startDrag();
		assertTrue(rows.target(hitbox, "victim"));
		assertTrue(rows.target(hitbox, "target"), "back to what it was");
		assertJson(json.replace("@", "$target"), rows);
		assertTrue(rows.target(hitbox, "victim"));
		rows.endDrag();
		assertFalse(rows.target(hitbox, "entity"), "nearby's where declares it");
		JsonObject renamed = JsonParser.parseString(json.replace("@", "$victim")).getAsJsonObject();
		renamed.getAsJsonArray("hitboxes").get(0).getAsJsonObject().addProperty("target", "victim");
		assertEquals(renamed, rows.json());
		assertLoads(rows, "renamed");
		assertFalse(rows.target(hitbox, "target"), "a block has it");
	}

	@Test
	void editsKeepValuesAndBlocks() {
		Rows rows = open("""
			{"values": {"reach": 4, "side": 2}, "hitboxes": [{"from": 0.2, "to": 0.4, "shape": "arc", "range": "$reach",
				"angle": {"type": "random", "min": 40, "max": 80}, "offset": [0, "$side", 1], "actions": []}]}""");
		Spot hitbox = new Spot(Kind.HITBOXES, "0");
		assertEquals(4, rows.hitbox(hitbox).hit().area().range(), "the default");
		assertEquals(90, rows.keys().area(hitbox, 0.3F).angle(), "nobody knows what a block gives");
		assertEquals(JsonParser.parseString("[3, \"$side\", 3]"), Rows.keep(rows.get(hitbox, "offset"), JsonParser.parseString("[3, 3, 3]")));
		rows.keys().add(hitbox, 0.3F);
		assertEquals("$reach", rows.keys().written(hitbox, 0.3F, "range").getAsString(), "the first keyframe takes over");
		assertEquals(rows.get(hitbox, "angle"), rows.keys().written(hitbox, 0.3F, "angle"));
		assertEquals(JsonParser.parseString("[0, \"$side\", 1]"), rows.keys().written(hitbox, 0.3F, "offset"));
		assertLoads(rows, "worked out");
		JsonElement angle = rows.get(hitbox, "angle");
		assertEquals(List.of(), load(rows).checkField(FILE, angle, ValueType.NUMBER, rows.variables(hitbox), null));
		assertEquals("value", load(rows).checkField(FILE, angle, ValueType.BOOLEAN, rows.variables(hitbox), null).getFirst().path());
	}

	@Test
	void refusedValuesGiveOneError() {
		Rows rows = open("""
			{"hitboxes": [{"from": 0.2, "to": 0.4, "shape": "sphere", "range": 3,
				"actions": [{"type": "attack", "attacker": "$this", "target": "$target", "damage": "$power"}]}], "values": {"power": [2]}}""");
		Spot hitbox = new Spot(Kind.HITBOXES, "0");
		Scripts scripts = load(rows);
		assertEquals(1, scripts.errors().size());
		assertEquals(List.of(), scripts.checkRow(FILE, rows.actions(hitbox), rows.variables(hitbox), null));
	}

	private static void assertAt(@Nullable Spot spot, String inside, String path) {
		assertEquals(new Rows.At(spot, inside), Rows.at("animation.zombie.slam", "ucm.animation.zombie.slam" + path), path);
	}

	@Test
	void errorPaths() {
		assertAt(new Spot(Kind.HITBOXES, "2"), "actions[0].of", ".hitboxes[2].actions[0].of");
		assertAt(new Spot(Kind.HITBOXES, "0"), "actions[1].then[0].of", ".hitboxes.actions[1].then[0].of");
		assertAt(new Spot(Kind.HITBOXES, "12"), "range", ".hitboxes[12].range");
		assertAt(new Spot(Kind.TICKS, "0"), "", ".ticks[0]");
		assertAt(new Spot(Kind.MOVEMENT, "1"), "keyframes.0.25", ".movement[1].keyframes.0.25");
		assertAt(new Spot(Kind.WINDOWS, "combo_2"), "from", ".windows.combo_2.from");
		assertAt(new Spot(Kind.EVENTS, "0.5"), "actions[0].key", ".events.0.5[0].key");
		assertAt(new Spot(Kind.EVENTS, "0.5"), "actions.of", ".events.0.5.of");
		assertAt(new Spot(Kind.EVENTS, "1"), "actions[3].then[0].value", ".events.1[3].then[0].value");
		assertAt(new Spot(Kind.EVENTS, "0.5"), "actions", ".events.0.5");
		assertAt(null, "values.Big Hit", ".values.Big Hit");
		assertAt(null, "", "");
		for (String other : List.of("ucm.animation.zombie.slam_2.events.0.5[0].key", "ucm.animation.zombie.slam.heavy.hitboxes[2].actions",
			"ucm.animation.zombie.hitboxes[2].actions", "animations.animation.zombie.slam.bones", "ucm"))
			assertNull(Rows.at("animation.zombie.slam", other), other);
	}
}
