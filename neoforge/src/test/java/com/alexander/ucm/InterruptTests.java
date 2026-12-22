package com.alexander.ucm;

import com.alexander.ucm.ai.GoalScript;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.MoveParser;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InterruptTests {
	private static final ResourceLocation FILE = ResourceLocation.parse("test:moves/stagger");

	private static String move(String interrupt) {
		return "{\"phases\": [{\"name\": \"a\", \"duration\": 4}, {\"name\": \"b\", \"duration\": 2, \"hit\": {\"shape\": \"sphere\", \"range\": 3" + interrupt + "}}]}";
	}

	private static Move.Interrupt interrupt(String block) {
		Move move = MoveParser.parse(FILE, JsonParser.parseString(move(block)));
		assertNotNull(move);
		return move.phases().get(1).hits().getFirst().interrupt();
	}

	private static LoadError error(String block) {
		List<LoadError> errors = new ArrayList<>();
		assertNull(MoveParser.parse(FILE, JsonParser.parseString(move(block)), errors));
		assertEquals(1, errors.size(), errors.toString());
		return errors.getFirst();
	}

	@Test
	void interruptsParse() {
		assertNull(interrupt(""));
		assertInterrupt(1.5F, 10, interrupt(", \"interrupt\": {\"damage\": 1.5, \"hitstun\": 10}"));
		assertInterrupt(1, 0, interrupt(", \"interrupt\": {}"));
		assertInterrupt(2, 0, interrupt(", \"interrupt\": {\"damage\": 2}"));
		assertInterrupt(1, 6, interrupt(", \"interrupt\": {\"hitstun\": 6}"));
		Move.Interrupt plain = interrupt(", \"interrupt\": {}");
		assertEquals(ResourceLocation.withDefaultNamespace("item.shield.break"), plain.sound().event().value().getLocation());
		assertEquals(ResourceLocation.withDefaultNamespace("enchanted_hit"), plain.particle());
		Move.Interrupt loud = interrupt(", \"interrupt\": {\"sound\": {\"id\": \"minecraft:block.anvil.land\", \"pitch\": 1.5}}");
		assertEquals(ResourceLocation.withDefaultNamespace("block.anvil.land"), loud.sound().event().value().getLocation());
		assertEquals(1.5F, loud.sound().pitch());
	}

	private static void assertInterrupt(float damage, int hitstun, Move.Interrupt interrupt) {
		assertEquals(damage, interrupt.damage());
		assertEquals(hitstun, interrupt.hitstun());
	}

	@Test
	void badInterruptsSayWhere() {
		String at = "phases[1].hit.interrupt.";
		assertEquals(at + "damage", error(", \"interrupt\": {\"damage\": -1}").path());
		assertEquals(at + "hitstun", error(", \"interrupt\": {\"hitstun\": -4}").path());
		assertEquals(at + "hitstun", error(", \"interrupt\": {\"hitstun\": 2.5}").path());
		assertEquals(at + "stun", error(", \"interrupt\": {\"stun\": 4}").path());
		assertEquals("phases[1].hit.interrupt", error(", \"interrupt\": 2").path());
	}

	@Test
	void freezeAndShake() {
		Move.Hit plain = MoveParser.parse(FILE, JsonParser.parseString(move(", \"interrupt\": {}"))).phases().get(1).hits().getFirst();
		assertEquals(2, plain.freeze());
		assertEquals(1, plain.shake());
		assertEquals(4, plain.interrupt().freeze());
		assertEquals(2, plain.interrupt().shake());
		Move.Hit set = MoveParser.parse(FILE, JsonParser.parseString(move(", \"freeze\": 10, \"shake\": 0, \"interrupt\": {\"freeze\": 6, \"shake\": 5}"))).phases().get(1).hits().getFirst();
		assertEquals(10, set.freeze());
		assertEquals(0, set.shake());
		assertEquals(6, set.interrupt().freeze());
		assertEquals(5, set.interrupt().shake());
		assertEquals("phases[1].hit.freeze", error(", \"freeze\": 11").path());
	}

	@Test
	void frozenTimeHoldsAndCatchesUp() {
		assertEquals(10, Playing.frozen(10, 10, 12));
		assertEquals(10, Playing.frozen(12, 10, 12));
		double last = 0;
		for (double now = 8; now < 20; now += 0.25) {
			double shown = Playing.frozen(now, 10, 12);
			assertTrue(shown >= last && shown <= now, now + " shows " + shown);
			last = shown;
		}
		assertTrue(Playing.frozen(13, 10, 12) < 13);
		assertEquals(15, Playing.frozen(15, 10, 12));
	}

	@Test
	void hitsNeverPutItMoreThanOneFreezeBehind() {
		Playing swing = new Playing(null, 0, 1, 0, 0);
		for (int tick = 10; tick < 20; tick++) {
			swing = swing.freeze(tick, 2);
			for (double now = tick; now < tick + 1; now += 0.25) assertTrue(now - swing.shown(now) <= 2, now + " shows " + swing.shown(now));
		}
		assertEquals(30, swing.shown(30));
	}

	@Test
	void onlyWhatWasPlayingHolds() {
		Playing swing = new Playing(null, 0, 1, 0, 0).freeze(10, 4);
		Playing next = new Playing(null, 11, 1, 0, 0);
		assertEquals(10, swing.shown(12));
		assertEquals(12, next.shown(12));
	}

	private static Scripts goal(String windup) {
		String json = """
			{"entities": "minecraft:pig", "priority": 0, "can_start": true, "phases": [
				{"name": "wind", "duration": 1%s}, {"name": "strike", "duration": 1}]}""".formatted(windup);
		return Scripts.load(Map.<ResourceLocation, JsonElement>of(ResourceLocation.parse("test:goals/bite"), JsonParser.parseString(json)), Side.SERVER, null);
	}

	@Test
	void windupPhasesParse() {
		Scripts marked = goal(", \"windup\": true");
		assertTrue(marked.errors().isEmpty(), marked.errors().toString());
		assertEquals(List.of(true, false), marked.goals().stream().flatMap(g -> g.phases().stream()).map(GoalScript.Phase::windup).toList());
		assertFalse(goal(", \"windup\": false").goals().isEmpty());
		Scripts bad = goal(", \"windup\": \"yes\"");
		assertEquals("phases[0].windup", bad.errors().getFirst().path());
	}
}
