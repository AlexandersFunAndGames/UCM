package com.alexander.ucm.gametest;

import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.PlayerMoves;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.script.Side;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class MoveTests {
	private static final String SLASH = """
		{"phases": [{"name": "swing", "duration": 4, "hit": {"shape": "sphere", "range": 2}}]}""";

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	private static Scripts load(GameTestHelper helper, String... pathsAndJson) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		for (int i = 0; i < pathsAndJson.length; i += 2) files.put(id(pathsAndJson[i]), JsonParser.parseString(pathsAndJson[i + 1]));
		return Scripts.load(files, Side.SERVER, helper.getLevel().registryAccess());
	}

	private static List<String> errors(Scripts scripts) {
		return scripts.errors().stream().map(e -> e.file().getPath() + " " + e.path()).sorted().toList();
	}

	@Nullable
	private static String weapon(Moves moves, ItemStack stack) {
		Weapon weapon = moves.weapon(stack);
		return weapon == null ? null : weapon.id().getPath();
	}

	@GameTest(template = "empty")
	public static void packFilesLoad(GameTestHelper helper) {
		Moves moves = Scripts.current().moves();
		Move slash = moves.move(id("slash"));
		helper.assertTrue(slash != null, "slash didn't load: " + Scripts.current().errors());
		helper.assertValueEqual(Move.ATTACK_SPEED, slash.length(), "length");
		helper.assertValueEqual(id("test.once"), slash.phases().get(0).animation(), "animation");
		helper.assertValueEqual(Move.Shape.ARC, slash.phases().get(1).hit().shape(), "hit shape");
		helper.assertValueEqual(20, slash.phases().get(1).hit().hitstun(), "hitstun");
		helper.assertValueEqual("swords", weapon(moves, new ItemStack(Items.IRON_SWORD)), "iron sword weapon");
		helper.assertValueEqual(15, moves.weapon(new ItemStack(Items.IRON_SWORD)).comboReset(), "combo_reset");
		helper.assertValueEqual(List.of(slash, slash), moves.weapon(new ItemStack(Items.IRON_SWORD)).attacks(), "attacks");
		helper.assertValueEqual(Map.of(2, slash), moves.weapon(new ItemStack(Items.IRON_SWORD)).keys(), "keys");
		helper.assertTrue(moves.weapon(new ItemStack(Items.STICK)) == null, "stick has a weapon");
		helper.assertTrue(moves.files().containsKey(id("weapons/swords")) && moves.files().containsKey(id("moves/slash")), "synced files " + moves.files().keySet());
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void badFieldsGiveErrors(GameTestHelper helper) {
		Scripts scripts = load(helper, "moves/slash", SLASH, "moves/negative", """
			{"cooldown": -1, "phases": [{"name": "a", "duration": 2}]}""", "moves/empty", """
			{"phases": []}""", "moves/bad_shape", """
			{"phases": [{"name": "a", "duration": 2, "hit": {"shape": "box", "range": 2, "size": [1, 1, 1]}}]}""", "moves/no_anim", """
			{"phases": [{"name": "a", "duration": 2, "animation": "ucmgametest:nope"}]}""", "moves/weights", """
			{"length": 10, "phases": [{"name": "a", "duration": 0.5}, {"name": "b", "duration": -1}]}""", "weapons/unknown", """
			{"items": ["minecraft:iron_sword"], "attacks": ["ucmgametest:missing"]}""", "weapons/broken", """
			{"items": ["minecraft:iron_sword"], "attacks": ["ucmgametest:empty"]}""", "weapons/no_item", """
			{"items": ["minecraft:not_an_item"], "attacks": ["ucmgametest:slash"]}""", "weapons/bad_keys", """
			{"items": ["minecraft:stick"], "attacks": ["ucmgametest:slash"], "keys": {"5": "ucmgametest:slash", "1": "ucmgametest:missing"}}""", "moves/huge", """
			{"phases": [{"name": "a", "duration": 2, "movement": {"impulse": [0, 5, 0], "input": 9}, "hit": {"shape": "sphere", "range": 65, "damage": 101}}]}""");
		helper.assertValueEqual(List.of("moves/bad_shape phases[0].hit.range", "moves/empty phases", "moves/huge phases[0].hit.damage", "moves/huge phases[0].hit.range",
			"moves/huge phases[0].movement.impulse[1]", "moves/huge phases[0].movement.input", "moves/negative cooldown", "moves/no_anim phases[0].animation",
			"moves/weights phases[1].duration", "weapons/bad_keys keys.1", "weapons/bad_keys keys.5", "weapons/broken attacks[0]", "weapons/no_item items[0]", "weapons/unknown attacks[0]"),
			errors(scripts), "errors " + scripts.errors());
		helper.assertTrue(scripts.moves().move(id("slash")) != null, "good move didn't load");
		helper.assertValueEqual(List.of(id("moves/slash")), List.copyOf(scripts.moves().files().keySet()), "only good files sync");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void tagsAndPriority(GameTestHelper helper) {
		Scripts scripts = load(helper, "moves/slash", SLASH, "weapons/swords", """
			{"items": ["#minecraft:swords"], "attacks": ["ucmgametest:slash"]}""", "weapons/diamond", """
			{"items": ["minecraft:diamond_sword"], "priority": 5, "attacks": ["ucmgametest:slash"]}""", "weapons/low", """
			{"items": ["minecraft:diamond_sword", "minecraft:stick"], "priority": -1, "attacks": ["ucmgametest:slash"]}""");
		scripts.moves().checkTies();
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		helper.assertValueEqual("diamond", weapon(scripts.moves(), new ItemStack(Items.DIAMOND_SWORD)), "diamond sword");
		helper.assertValueEqual("swords", weapon(scripts.moves(), new ItemStack(Items.IRON_SWORD)), "iron sword");
		helper.assertValueEqual("low", weapon(scripts.moves(), new ItemStack(Items.STICK)), "stick");
		helper.assertTrue(scripts.moves().weapon(new ItemStack(Items.IRON_AXE)) == null, "iron axe has a weapon");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void tieIsAnError(GameTestHelper helper) {
		Scripts scripts = load(helper, "moves/slash", SLASH, "weapons/swords", """
			{"items": ["#minecraft:swords"], "attacks": ["ucmgametest:slash"]}""", "weapons/iron", """
			{"items": ["minecraft:iron_sword"], "attacks": ["ucmgametest:slash"]}""");
		scripts.moves().checkTies();
		helper.assertValueEqual(List.of("weapons/swords priority"), errors(scripts), "errors " + scripts.errors());
		String message = scripts.errors().get(0).message();
		helper.assertTrue(message.startsWith("ties with ucmgametest:weapons/iron for minecraft:iron_sword"), "tie message: " + message);
		helper.assertValueEqual("iron", weapon(scripts.moves(), new ItemStack(Items.IRON_SWORD)), "first file wins the tie");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void unknownTagIsAnError(GameTestHelper helper) {
		Scripts scripts = load(helper, "moves/slash", SLASH, "weapons/tagged", """
			{"items": ["#ucmgametest:nope"], "attacks": ["ucmgametest:slash"]}""");
		scripts.moves().checkTies();
		helper.assertValueEqual(List.of("weapons/tagged items"), errors(scripts), "errors " + scripts.errors());
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void syncedFilesParseToTheSameWeapon(GameTestHelper helper) {
		Moves server = Scripts.current().moves();
		Moves client = Moves.load(server.files(), id -> true, id -> true, new ArrayList<>());
		ItemStack sword = new ItemStack(Items.IRON_SWORD);
		helper.assertValueEqual(server.weapon(sword), client.weapon(sword), "weapon");
		helper.assertValueEqual(server.move(id("slash")), client.move(id("slash")), "move");
		helper.assertValueEqual(server.files(), client.files(), "files");
		helper.succeed();
	}

	@GameTest(template = "empty", timeoutTicks = 100)
	public static void serverChecksMoveStarts(GameTestHelper helper) {
		Move slash = Scripts.current().moves().move(id("slash"));
		Player spectator = helper.makeMockPlayer(GameType.SPECTATOR);
		spectator.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		helper.assertFalse(PlayerMoves.start(spectator, slash, 0, 1), "spectator started a move");
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.getAttribute(Attributes.ATTACK_SPEED).setBaseValue(0.5);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
		helper.assertFalse(PlayerMoves.start(player, slash, 0, 1), "started with a stick");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		helper.assertFalse(PlayerMoves.start(player, slash, 2, 1), "index past the combo list");
		helper.assertFalse(PlayerMoves.start(player, slash, 1, 1), "finisher without the first step");
		helper.assertTrue(PlayerMoves.start(player, slash, 0, 1), "first step");
		helper.assertFalse(PlayerMoves.start(player, slash, 1, 2), "started during the windup");
		for (int i = 0; i < 10; i++) PlayerMoves.tick(player);
		helper.assertTrue(PlayerMoves.timeline(player).phase() == slash.phases().get(0), "ticked on the tick it started");
		helper.runAfterDelay(1, () -> {
			for (int i = 0; i < 10; i++) PlayerMoves.tick(player);
			helper.assertTrue(PlayerMoves.start(player, slash, 1, 3), "next step in the combo window");
		});
		helper.runAfterDelay(2, () -> {
			for (int i = 0; i < 40; i++) PlayerMoves.tick(player);
			helper.assertTrue(PlayerMoves.timeline(player) == null, "move never ended");
			helper.assertFalse(PlayerMoves.start(player, slash, 0, 4), "started on cooldown");
		});
		helper.runAfterDelay(33, () -> {
			helper.assertTrue(PlayerMoves.start(player, slash, 0, 5), "cooldown never ended");
			PlayerMoves.forget(player);
			Animator.forget(player);
			helper.succeed();
		});
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void itemSwitchEndsTheMove(GameTestHelper helper) {
		Move slash = Scripts.current().moves().move(id("slash"));
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		helper.assertTrue(PlayerMoves.start(player, slash, 0, 1), "first step");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
		PlayerMoves.tick(player);
		helper.assertTrue(PlayerMoves.timeline(player) != null, "same weapon on another sword ended the move");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
		PlayerMoves.tick(player);
		helper.assertTrue(PlayerMoves.timeline(player) == null, "switching to a stick kept the move");
		PlayerMoves.forget(player);
		Animator.forget(player);
		helper.succeed();
	}
}
