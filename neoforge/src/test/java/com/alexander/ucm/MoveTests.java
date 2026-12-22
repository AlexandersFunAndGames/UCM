package com.alexander.ucm;

import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.Timeline;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoveTests {
	private static Move move(int length, float... durations) {
		List<Move.Phase> phases = new ArrayList<>();
		for (int i = 0; i < durations.length; i++) phases.add(new Move.Phase("p" + i, durations[i], null, null, false, null, List.of(), false, false, false, false, null, null, null, null, List.of()));
		return new Move(ResourceLocation.fromNamespaceAndPath("test", "move"), phases, 0, length, false, null);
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

	private static Move parsed(String phases) {
		return Moves.parse(ResourceLocation.fromNamespaceAndPath("test", "moves/move"), JsonParser.parseString("{\"phases\": [" + phases + "]}"));
	}

	@Test
	void landingCutsThePhaseShort() {
		Timeline timeline = new Timeline(parsed("""
			{"name": "rise", "duration": 2}, {"name": "slam", "duration": 40, "land": true}, {"name": "impact", "duration": 3}"""), 4);
		timeline.land(0);
		assertFalse(timeline.advance());
		assertTrue(timeline.advance());
		assertEquals(1, timeline.index());
		for (int i = 0; i < 5; i++) assertFalse(timeline.advance());
		assertFalse(timeline.near(2, 2));
		timeline.land(1);
		timeline.land(1);
		assertTrue(timeline.near(2, 2));
		assertTrue(timeline.advance());
		assertEquals(2, timeline.index());
		for (int i = 0; i < 3; i++) {
			assertFalse(timeline.done());
			timeline.advance();
		}
		assertTrue(timeline.done());
	}

	@Test
	void landingBeforeThePhaseLeavesItOneTick() {
		Timeline timeline = new Timeline(parsed("""
			{"name": "rise", "duration": 2}, {"name": "slam", "duration": 40, "land": true}, {"name": "impact", "duration": 3}"""), 4);
		timeline.land(1);
		assertFalse(timeline.advance());
		assertTrue(timeline.advance());
		assertEquals(1, timeline.index());
		assertTrue(timeline.advance());
		assertEquals(2, timeline.index());
	}

	@Test
	void carryingStartsANewRound() {
		String hit = "\"duration\": 2, \"hit\": {\"shape\": \"sphere\", \"range\": 2}";
		Move plain = parsed("{\"name\": \"a\", " + hit + "}, {\"name\": \"b\", " + hit + "}");
		assertEquals(0, plain.round(1));
		Move slam = parsed("{\"name\": \"a\", " + hit + "}, {\"name\": \"up\", \"duration\": 2, \"carry\": true}, {\"name\": \"b\", " + hit + "}, {\"name\": \"c\", " + hit + "}");
		assertEquals(0, slam.round(0));
		assertEquals(1, slam.round(2));
		assertEquals(1, slam.round(3));
	}

	@Test
	void hitAgainStartsANewRound() {
		String hit = "\"duration\": 2, \"hit\": {\"shape\": \"sphere\", \"range\": 2}";
		Move slashes = parsed("{\"name\": \"a\", " + hit + "}, {\"name\": \"b\", \"hit_again\": true, " + hit + "}, {\"name\": \"c\", " + hit + "}");
		assertEquals(0, slashes.round(0));
		assertEquals(1, slashes.round(1));
		assertEquals(1, slashes.round(2));
	}

	@Test
	void hitsPickAHand() {
		Move both = parsed("{\"name\": \"a\", \"duration\": 2, \"hit\": [{\"shape\": \"sphere\", \"range\": 2, \"hand\": \"off\"}, {\"shape\": \"sphere\", \"range\": 2}]}");
		assertEquals(List.of(InteractionHand.OFF_HAND, InteractionHand.MAIN_HAND), both.phases().getFirst().hits().stream().map(Move.Hit::hand).toList());
		assertEquals(InteractionHand.MAIN_HAND, both.hand());
		assertEquals(InteractionHand.OFF_HAND, parsed("{\"name\": \"a\", \"duration\": 2, \"hit\": {\"shape\": \"sphere\", \"range\": 2, \"hand\": \"off\"}}").hand());
		List<LoadError> errors = new ArrayList<>();
		Moves.parse(ResourceLocation.fromNamespaceAndPath("test", "moves/move"), JsonParser.parseString("{\"phases\": [{\"name\": \"a\", \"duration\": 2, \"hit\": {\"shape\": \"thrown\", \"range\": 5, \"hand\": \"off\"}}]}").getAsJsonObject(), errors);
		assertEquals(List.of("phases[0].hit.hand"), errors.stream().map(LoadError::path).toList());
	}

	private static List<Boolean> windows(String phases) {
		return parsed(phases).phases().stream().map(Move.Phase::combo).toList();
	}

	@Test
	void windowOpensAfterTheLastHit() {
		String hit = "\"duration\": 2, \"hit\": {\"shape\": \"sphere\", \"range\": 2}";
		assertEquals(List.of(false, false, false, true, true), windows("{\"name\": \"a\", " + hit + "}, {\"name\": \"b\", \"duration\": 2}, {\"name\": \"c\", " + hit + "}, {\"name\": \"d\", \"duration\": 2}, {\"name\": \"e\", \"duration\": 2}"));
		assertEquals(List.of(true, false), windows("{\"name\": \"a\", \"combo\": true, " + hit + "}, {\"name\": \"b\", \"duration\": 2, \"combo\": false}"));
		assertEquals(List.of(false, false), windows("{\"name\": \"a\", \"duration\": 2}, {\"name\": \"b\", \"duration\": 2}"));
	}

	@Test
	void serverWindowIsTwoTicksWider() {
		Timeline timeline = new Timeline(parsed("""
			{"name": "windup", "duration": 5}, {"name": "cancel", "duration": 2, "combo": true}, {"name": "strike", "duration": 10, "hit": {"shape": "sphere", "range": 2}},
			{"name": "recover", "duration": 6}"""), 4);
		List<Integer> open = new ArrayList<>();
		for (int tick = 0; !timeline.done(); tick++) {
			if (timeline.comboOpen(2, 2)) open.add(tick);
			timeline.advance();
		}
		assertEquals(List.of(3, 4, 5, 6, 7, 8, 15, 16, 17, 18, 19, 20, 21, 22), open);
	}

	@Test
	void comboFieldsParse() {
		JsonElement slash = JsonParser.parseString("{\"early_clicks\": true, \"phases\": [{\"name\": \"a\", \"duration\": 2}]}");
		ResourceLocation file = ResourceLocation.fromNamespaceAndPath("test", "moves/slash");
		assertTrue(Moves.parse(file, slash).earlyClicks());
		assertFalse(parsed("{\"name\": \"a\", \"duration\": 2}").earlyClicks());
		Moves moves = Moves.load(Map.of(file, slash, ResourceLocation.fromNamespaceAndPath("test", "weapons/sword"), JsonParser.parseString("{\"items\": [\"minecraft:iron_sword\"], \"attacks\": [\"test:slash\"]}")),
			id -> true, id -> Map.of(), new ArrayList<>());
		assertEquals(10, moves.weapons().getFirst().comboReset());
	}

	@Test
	void betterCombatWeaponsStayVanilla() {
		Map<ResourceLocation, JsonElement> files = Map.of(
			ResourceLocation.fromNamespaceAndPath("test", "moves/slash"), JsonParser.parseString("{\"phases\": [{\"name\": \"a\", \"duration\": 2}]}"),
			ResourceLocation.fromNamespaceAndPath("test", "weapons/swords"), JsonParser.parseString("{\"items\": [\"minecraft:iron_sword\", \"minecraft:golden_sword\"], \"attacks\": [\"test:slash\"]}"));
		List<LoadError> errors = new ArrayList<>();
		Moves moves = Moves.load(files, id -> true, id -> Map.of(), errors);
		assertEquals(List.of(), errors);
		assertNotNull(moves.weapon(new ItemStack(Items.IRON_SWORD), ItemStack.EMPTY));
		Moves.betterCombat = stack -> stack.is(Items.IRON_SWORD);
		try {
			assertNull(moves.weapon(new ItemStack(Items.IRON_SWORD), ItemStack.EMPTY));
			assertNotNull(moves.weapon(new ItemStack(Items.GOLDEN_SWORD), ItemStack.EMPTY));
		} finally {
			Moves.betterCombat = stack -> false;
		}
		assertNotNull(moves.weapon(new ItemStack(Items.IRON_SWORD), ItemStack.EMPTY));
	}

	@Test
	void namesAreKeysTextOrComponents() {
		assertEquals(Component.translatable("move.test.slam"), named("\"move.test.slam\"").title());
		assertEquals("Big Slam", named("\"Big Slam\"").title().getString());
		assertEquals(Component.literal("Slam").withStyle(ChatFormatting.RED), named("{\"text\": \"Slam\", \"color\": \"red\"}").title());
		assertEquals("Air slam", named(null).title().getString());
		assertNull(named("5"));
		assertNull(named("\" \""));
	}

	private static Move named(String name) {
		String json = "{" + (name == null ? "" : "\"name\": " + name + ", ") + "\"phases\": [{\"name\": \"a\", \"duration\": 1}]}";
		return Moves.parse(ResourceLocation.parse("ucm_air_slam:moves/air_slam"), JsonParser.parseString(json));
	}
}
