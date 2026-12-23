package com.alexander.ucm;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.editor.anim.Rows.Kind;
import com.alexander.ucm.editor.anim.Rows.Spot;
import com.alexander.ucm.script.Side;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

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

	private static void assertJson(String expected, Rows rows) {
		assertEquals(JsonParser.parseString(expected), rows.json());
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
	void rowsKeepOutOfEachOthersWay() {
		Rows rows = open("""
			{"events": {"0.2": [], "0.5": ["a"]}, "movement": [{"from": 0.1, "to": 0.3}, {"from": 0.7, "to": 0.9}, {"from": 0.4, "to": 0.5}], "windows": {"combo": {"from": 0.4, "linger": 5}}}""");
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
		Rows odd = new Rows(FILE, "animation.slam", JsonParser.parseString("{\"hitboxes\": [{\"from\": 0.2, \"to\": 0.41667}]}").getAsJsonObject(), 0.41667F);
		odd.moveStart(last, 0.1F, false);
		assertEquals(0.4166F, odd.row(last).to(), "not rounded past the end");
	}

	@Test
	void editsLeaveTheRestAlone() {
		String json = """
			{"evnts": {"0.1": []}, "ticks": [5, {"from": "x", "acts": []}, {"from": 0.5, "to": 0.6, "note": "mine"}], "stops": {"from": 0.5, "input": "use", "note": 1}, "values": {"damage": 2}}""";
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
		assertEquals("windup_2", open("{\"windows\": {\"windup\": {\"from\": 0.5}}}").duplicate(new Spot(Kind.WINDOWS, "windup")).at(), "the next attack can start in combo");
	}

	@Test
	void undoGoesBackInTheOrderOfTheEdits() {
		Rows rows = open("{}"), other = open("{}");
		rows.add(Kind.CARRY, 0);
		other.add(Kind.CARRY, 0);
		rows.add(Kind.SKIPS, 0);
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
	void newRowsLoad() {
		for (float time : new float[]{0, 0.5F, 1}) {
			Rows rows = open("{}");
			for (Kind kind : Kind.values()) assertNotNull(rows.add(kind, time), kind + " at " + time);
			assertEquals(Kind.values().length, rows.rows().size());
			JsonObject file = JsonParser.parseString("{\"animations\": {\"animation.slam\": {\"animation_length\": 1, \"bones\": {}}}, \"ucm\": {}}").getAsJsonObject();
			file.getAsJsonObject("ucm").add("animation.slam", rows.json());
			Scripts scripts = Scripts.load(Map.<ResourceLocation, JsonElement>of(FILE, file), Side.SERVER, null);
			assertEquals(List.of(), scripts.errors(), "added at " + time);
			assertEquals(1, scripts.animationHitboxes().size() * scripts.animationEvents().size() * scripts.animationTicks().size(), "rows with actions");
		}
	}
}
