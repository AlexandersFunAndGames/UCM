package com.alexander.ucm;

import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class MoveTests {
	private static Move move(int length, float... durations) {
		List<Move.Phase> phases = new ArrayList<>();
		for (int i = 0; i < durations.length; i++) phases.add(new Move.Phase("p" + i, durations[i], null, null, false, null, null, false, null, null, null, null));
		return new Move(ResourceLocation.fromNamespaceAndPath("test", "move"), phases, 0, length);
	}

	@Test
	void ticksStayTicksWithoutLength() {
		assertArrayEquals(new int[] {3, 5, 2}, move(0, 3, 5, 2).durations(1.6));
	}

	@Test
	void swordSpeedScalesWeights() {
		int[] ticks = move(Move.ATTACK_SPEED, 1, 1, 2).durations(1.6);
		assertArrayEquals(new int[] {3, 3, 7}, ticks);
		assertEquals(13, Arrays.stream(ticks).sum());
	}

	@Test
	void axeSpeedIsTwentyTicks() {
		assertEquals(20, Arrays.stream(move(Move.ATTACK_SPEED, 1, 3, 1).durations(1.0)).sum());
	}

	@Test
	void fixedLengthKeepsTotal() {
		assertArrayEquals(new int[] {3, 4, 3}, move(10, 1, 1, 1).durations(4));
	}

	@Test
	void everyPhaseGetsATick() {
		assertArrayEquals(new int[] {1, 4, 1}, move(Move.ATTACK_SPEED, 0.1f, 10, 0.1f).durations(4));
	}

	@Test
	void zeroSpeedIsCapped() {
		assertEquals(1200, Arrays.stream(move(Move.ATTACK_SPEED, 1, 1).durations(0)).sum());
	}

	@Test
	void betterCombatWeaponsStayVanilla() {
		Map<ResourceLocation, JsonElement> files = Map.of(
			ResourceLocation.fromNamespaceAndPath("test", "moves/slash"), JsonParser.parseString("{\"phases\": [{\"name\": \"a\", \"duration\": 2}]}"),
			ResourceLocation.fromNamespaceAndPath("test", "weapons/swords"), JsonParser.parseString("{\"items\": [\"minecraft:iron_sword\", \"minecraft:golden_sword\"], \"attacks\": [\"test:slash\"]}"));
		List<LoadError> errors = new ArrayList<>();
		Moves moves = Moves.load(files, id -> true, id -> Map.of(), errors);
		assertEquals(List.of(), errors);
		assertNotNull(moves.weapon(new ItemStack(Items.IRON_SWORD)));
		Moves.betterCombat = stack -> stack.is(Items.IRON_SWORD);
		try {
			assertNull(moves.weapon(new ItemStack(Items.IRON_SWORD)));
			assertNotNull(moves.weapon(new ItemStack(Items.GOLDEN_SWORD)));
		} finally {
			Moves.betterCombat = stack -> false;
		}
		assertNotNull(moves.weapon(new ItemStack(Items.IRON_SWORD)));
	}
}
