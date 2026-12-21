package com.alexander.ucm;

import com.alexander.ucm.ai.GoalScript;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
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
		Move move = Moves.parse(FILE, JsonParser.parseString(move(block)));
		assertNotNull(move);
		return move.phases().get(1).hits().getFirst().interrupt();
	}

	private static LoadError error(String block) {
		List<LoadError> errors = new ArrayList<>();
		assertNull(Moves.parse(FILE, JsonParser.parseString(move(block)), errors));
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
