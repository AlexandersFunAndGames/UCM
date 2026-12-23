package com.alexander.ucm.gametest;

import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.anim.WeaponDraft;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.PlayerMoves;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.neoforge.MoveCancelPayload;
import com.alexander.ucm.neoforge.MovePlayPayload;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ScriptFunction;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.store.DataKey;
import com.alexander.ucm.store.DataStore;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.commands.CommandSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.ChannelAttributes;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class MoveTests {
	private static final String SLASH = """
		{"phases": [{"name": "swing", "duration": 4, "hit": {"shape": "sphere", "range": 2}}]}""";
	private static final List<PlayLevelSoundEvent.AtPosition> SOUNDS = new ArrayList<>();

	static {
		NeoForge.EVENT_BUS.addListener(PlayLevelSoundEvent.AtPosition.class, event -> {
			if (event.getSound() != null && event.getSound().value().getLocation().getNamespace().equals("ucmgametest")) SOUNDS.add(event);
		});
	}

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
		Weapon weapon = moves.weapon(stack, ItemStack.EMPTY);
		return weapon == null ? null : weapon.id().getPath();
	}

	@GameTest(template = "empty")
	public static void packFilesLoad(GameTestHelper helper) {
		Moves moves = Scripts.current().moves();
		Move slash = moves.move(id("slash"));
		helper.assertTrue(slash != null, "slash didn't load: " + Scripts.current().errors());
		helper.assertValueEqual(Move.ATTACK_SPEED, slash.length(), "length");
		helper.assertValueEqual(id("test.once"), slash.phases().get(0).animation(), "animation");
		helper.assertValueEqual(Move.Shape.ARC, slash.phases().get(1).hits().getFirst().area().shape(), "hit shape");
		helper.assertValueEqual(20, slash.phases().get(1).hits().getFirst().hitstun(), "hitstun");
		helper.assertValueEqual("swords", weapon(moves, new ItemStack(Items.IRON_SWORD)), "iron sword weapon");
		helper.assertValueEqual(15, moves.weapon(new ItemStack(Items.IRON_SWORD), ItemStack.EMPTY).comboReset(), "combo_reset");
		helper.assertValueEqual(List.of(slash, moves.move(id("jab"))), moves.weapon(new ItemStack(Items.IRON_SWORD), ItemStack.EMPTY).attacks(), "attacks");
		helper.assertValueEqual(Map.of(2, slash), moves.weapon(new ItemStack(Items.IRON_SWORD), ItemStack.EMPTY).keys(), "keys");
		helper.assertTrue(moves.weapon(new ItemStack(Items.STICK), ItemStack.EMPTY) == null, "stick has a weapon");
		helper.assertTrue(moves.files().containsKey(id("weapons/swords")) && moves.files().containsKey(id("moves/slash")), "synced files " + moves.files().keySet());
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void badFieldsGiveErrors(GameTestHelper helper) {
		Scripts scripts = load(helper, "moves/slash", SLASH, "moves/negative", """
			{"cooldown": -1, "phases": [{"name": "a", "duration": 2}]}""", "moves/bad_crit", """
			{"phases": [{"name": "a", "duration": 2, "hit": {"shape": "sphere", "range": 2, "crit": 1}}]}""", "moves/empty", """
			{"phases": []}""", "moves/bad_shape", """
			{"phases": [{"name": "a", "duration": 2, "hit": {"shape": "box", "range": 2, "size": [1, 1, 1]}}]}""", "moves/no_anim", """
			{"phases": [{"name": "a", "duration": 2, "animation": "ucmgametest:nope"}]}""", "moves/weights", """
			{"length": 10, "phases": [{"name": "a", "duration": 0.5}, {"name": "b", "duration": -1}]}""", "weapons/unknown", """
			{"items": ["minecraft:iron_sword"], "attacks": ["ucmgametest:missing"]}""", "weapons/broken", """
			{"items": ["minecraft:iron_sword"], "attacks": ["ucmgametest:empty"]}""", "weapons/no_item", """
			{"items": ["minecraft:not_an_item"], "attacks": ["ucmgametest:slash"]}""", "weapons/bad_keys", """
			{"items": ["minecraft:stick"], "attacks": ["ucmgametest:slash"], "keys": {"5": "ucmgametest:slash", "1": "ucmgametest:missing"}}""", "moves/huge", """
			{"phases": [{"name": "a", "duration": 2, "movement": {"impulse": [0, 5, 0], "input": 9}, "hit": {"shape": "sphere", "range": 65, "damage": 101}}]}""", "moves/keys", """
			{"phases": [{"name": "a", "duration": 2, "hit": {"shape": "arc", "range": 2, "yaw": 400, "keyframes": {"2": {}, "start": {}, "0": {"size": [1, 1, 1], "damage": 2}, "1": {"offset": [0, 99, 0]}}}}]}""", "moves/no_keys", """
			{"phases": [{"name": "a", "duration": 2, "hit": {"shape": "arc", "range": 2, "keyframes": []}}]}""");
		helper.assertValueEqual(List.of("moves/bad_crit phases[0].hit.crit", "moves/bad_shape phases[0].hit.range", "moves/empty phases", "moves/huge phases[0].hit.damage", "moves/huge phases[0].hit.range",
			"moves/huge phases[0].movement.impulse[1]", "moves/huge phases[0].movement.input", "moves/keys phases[0].hit.keyframes.0.damage", "moves/keys phases[0].hit.keyframes.0.size",
			"moves/keys phases[0].hit.keyframes.1.offset[1]", "moves/keys phases[0].hit.keyframes.2", "moves/keys phases[0].hit.keyframes.start", "moves/keys phases[0].hit.yaw", "moves/negative cooldown", "moves/no_anim phases[0].animation", "moves/no_keys phases[0].hit.keyframes",
			"moves/weights phases[1].duration", "weapons/bad_keys keys.1", "weapons/bad_keys keys.5", "weapons/broken attacks[0]", "weapons/unknown attacks[0]"),
			errors(scripts), "errors " + scripts.errors());
		helper.assertTrue(scripts.moves().move(id("slash")) != null, "good move didn't load");
		helper.assertValueEqual(Set.of(id("moves/slash"), id("weapons/no_item")), scripts.moves().files().keySet(), "only good files sync");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void firstPersonCompanion(GameTestHelper helper) {
		Scripts scripts = load(helper, "animations/fp", """
			{"animations": {"animation.fp": {"animation_length": 1, "bones": {"right_arm": {"rotation": {"0": [0, 0, 0], "1": [-45, 0, 0]}}}}}}""", "moves/none", """
			{"phases": [{"name": "a", "duration": 2}]}""", "moves/default", """
			{"phases": [{"name": "a", "duration": 2, "animation": "ucmgametest:fp"}]}""", "moves/vanilla", """
			{"phases": [{"name": "a", "duration": 2, "animation": "ucmgametest:fp", "first_person": "vanilla"}]}""", "moves/word", """
			{"phases": [{"name": "a", "duration": 2, "animation": "ucmgametest:fp", "first_person": "hands"}]}""", "moves/model", """
			{"phases": [{"name": "a", "duration": 2, "animation": "ucmgametest:fp", "first_person": "model"}]}""", "moves/known", """
			{"phases": [{"name": "a", "duration": 2, "first_person": "ucmgametest:fp"}]}""", "moves/unknown", """
			{"phases": [{"name": "a", "duration": 2, "first_person": "ucmgametest:nope"}]}""", "moves/bad", """
			{"phases": [{"name": "a", "duration": 2, "first_person": 4}]}""", "moves/model_alone", """
			{"phases": [{"name": "a", "duration": 2, "first_person": "model"}]}""", "moves/same", """
			{"phases": [{"name": "a", "duration": 2, "animation": "ucmgametest:fp", "first_person": "ucmgametest:fp"}]}""", "animations/own", """
			{"animations": {"animation.own": {"animation_length": 1, "bones": {"right_arm": {"rotation": [5, 0, 0]}}}}}""", "moves/own", """
			{"phases": [{"name": "a", "duration": 2, "animation": "ucmgametest:fp", "first_person": {"model": "ucmgametest:own"}}]}""", "moves/own_alone", """
			{"phases": [{"name": "a", "duration": 2, "first_person": {"model": "ucmgametest:own"}}]}""", "moves/own_empty", """
			{"phases": [{"name": "a", "duration": 2, "animation": "ucmgametest:fp", "first_person": {}}]}""", "moves/own_key", """
			{"phases": [{"name": "a", "duration": 2, "animation": "ucmgametest:fp", "first_person": {"model": "ucmgametest:own", "hands": 1}}]}""", "moves/own_unknown", """
			{"phases": [{"name": "a", "duration": 2, "animation": "ucmgametest:fp", "first_person": {"model": "ucmgametest:nope"}}]}""");
		helper.assertValueEqual(List.of("moves/bad phases[0].first_person", "moves/model_alone phases[0].first_person", "moves/own_alone phases[0].first_person", "moves/own_empty phases[0].first_person",
			"moves/own_key phases[0].first_person.hands", "moves/own_unknown phases[0].first_person", "moves/same phases[0].first_person",
			"moves/unknown phases[0].first_person", "moves/word phases[0].first_person"), errors(scripts), "errors " + scripts.errors());
		Move.Phase none = scripts.moves().move(id("none")).phases().get(0);
		helper.assertTrue(none.firstPerson() == null && !none.model(), "none has a companion");
		Move.Phase fallback = scripts.moves().move(id("default")).phases().get(0);
		helper.assertTrue(fallback.firstPerson() == null && fallback.model(), "animation without first_person isn't model " + fallback);
		Move.Phase vanilla = scripts.moves().move(id("vanilla")).phases().get(0);
		helper.assertTrue(vanilla.firstPerson() == null && !vanilla.model(), "vanilla phase " + vanilla);
		Move.Phase model = scripts.moves().move(id("model")).phases().get(0);
		helper.assertTrue(model.firstPerson() == null && model.model(), "model phase " + model);
		Move.Phase own = scripts.moves().move(id("own")).phases().get(0);
		helper.assertTrue(own.model() && id("own").equals(own.firstPerson()) && id("fp").equals(own.played()), "own version phase " + own);
		Move.Phase known = scripts.moves().move(id("known")).phases().get(0);
		helper.assertValueEqual(id("fp"), known.firstPerson(), "first_person id");
		helper.assertTrue(!known.model(), "known id set model");
		helper.assertValueEqual(id("fp"), known.played(), "first person only phase plays the companion");
		helper.assertTrue(new Playing(scripts.animation(id("fp")), 0, 1, 0, 0, id("fp"), false, false, 0).firstPersonOnly(), "companion as the animation isn't first person only");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void playAnimationFirstPerson(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/play", """
			{"params": {"e": "living", "fp": "string"},
			 "body": [{"type": "play_animation", "of": "$e", "animation": "ucmgametest:test.loop", "first_person": "$fp"}]}""");
		helper.assertTrue(scripts.errors().isEmpty(), "play_animation with first_person didn't compile: " + scripts.errors());
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		scripts.function(id("play")).invoke(new Ctx(0, 100_000), zombie, "model");
		Playing playing = Animator.active(zombie).get(0);
		helper.assertTrue(playing.model() && playing.firstPerson() == null, "model playing " + playing);
		scripts.function(id("play")).invoke(new Ctx(0, 100_000), zombie, "ucmgametest:test.once");
		playing = Animator.active(zombie).get(0);
		helper.assertValueEqual(id("test.once"), playing.firstPerson(), "companion id");
		try {
			scripts.function(id("play")).invoke(new Ctx(0, 100_000), zombie, "ucmgametest:test.loop");
			helper.fail("played an animation as its own first person companion");
		} catch (ScriptException e) {
			helper.assertTrue(e.getMessage().contains("same as animation"), "error says why: " + e.getMessage());
		}
		try {
			scripts.function(id("play")).invoke(new Ctx(0, 100_000), zombie, "ucmgametest:nope");
			helper.fail("played a first person animation that doesn't exist");
		} catch (ScriptException e) {
			helper.assertTrue(e.getMessage().contains("ucmgametest:nope"), "error names the id: " + e.getMessage());
		}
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
		helper.assertTrue(scripts.moves().weapon(new ItemStack(Items.IRON_AXE), ItemStack.EMPTY) == null, "iron axe has a weapon");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void twoHandedPutsTheOffHandAway(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		ItemStack shield = new ItemStack(Items.SHIELD);
		player.setItemInHand(InteractionHand.OFF_HAND, shield);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
		player.gameMode.useItem(player, helper.getLevel(), shield, InteractionHand.OFF_HAND);
		helper.assertTrue(player.isUsingItem(), "a stick keeps the shield down");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_AXE));
		player.doTick();
		helper.assertFalse(player.isUsingItem(), "shield still up with a two handed weapon");
		player.gameMode.useItem(player, helper.getLevel(), shield, InteractionHand.OFF_HAND);
		helper.assertFalse(player.isUsingItem(), "shield came up with a two handed weapon");
		helper.assertTrue(player.getOffhandItem() == shield, "the shield left its slot");
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void twoHandedAxeStripsWithShield(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		ItemStack axe = new ItemStack(Items.NETHERITE_AXE);
		player.setItemInHand(InteractionHand.MAIN_HAND, axe);
		player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
		BlockPos log = new BlockPos(1, 1, 1);
		helper.setBlock(log, Blocks.OAK_LOG);
		BlockHitResult hit = new BlockHitResult(helper.absoluteVec(Vec3.atCenterOf(log)), Direction.NORTH, helper.absolutePos(log), false);
		player.gameMode.useItemOn(player, helper.getLevel(), axe, InteractionHand.MAIN_HAND, hit);
		helper.assertBlockPresent(Blocks.STRIPPED_OAK_LOG, log);
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void twoHandedNeverCountsAsOffHand(GameTestHelper helper) {
		Moves moves = load(helper, "moves/slash", SLASH, "weapons/heavy", """
			{"items": ["minecraft:netherite_axe"], "two_handed": true, "attacks": ["ucmgametest:slash"]}""", "weapons/axe", """
			{"items": ["#minecraft:axes"], "priority": -1, "attacks": ["ucmgametest:slash"]}""", "weapons/dual", """
			{"parent": "ucmgametest:axe", "offhand": ["#minecraft:axes"]}""").moves();
		ItemStack axe = new ItemStack(Items.IRON_AXE);
		helper.assertValueEqual("dual", moves.weapon(axe, new ItemStack(Items.STONE_AXE)).id().getPath(), "two small axes");
		helper.assertValueEqual("axe", moves.weapon(axe, new ItemStack(Items.NETHERITE_AXE)).id().getPath(), "a two handed one in the off hand");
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
	public static void enchantmentsPickTheFile(GameTestHelper helper) {
		HolderLookup<Enchantment> all = helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		ItemStack plain = new ItemStack(Items.GOLDEN_HOE), sharp = plain.copy(), sharper = plain.copy(), burning = plain.copy(), book = new ItemStack(Items.ENCHANTED_BOOK);
		sharp.enchant(all.getOrThrow(Enchantments.SHARPNESS), 3);
		sharper.enchant(all.getOrThrow(Enchantments.SHARPNESS), 5);
		sharper.enchant(all.getOrThrow(Enchantments.UNBREAKING), 1);
		burning.enchant(all.getOrThrow(Enchantments.FIRE_ASPECT), 2);
		book.enchant(all.getOrThrow(Enchantments.MENDING), 1);
		String attacks = "\"attacks\": [\"ucmgametest:slash\"]}";
		Moves moves = load(helper, "moves/slash", SLASH, "weapons/hoe", "{\"items\": [\"minecraft:golden_hoe\"], " + attacks,
			"weapons/sharp", "{\"items\": [{\"item\": \"minecraft:golden_hoe\", \"components\": {\"minecraft:enchantments\": {\"minecraft:sharpness\": 1}}}], " + attacks,
			"weapons/sharper", "{\"items\": [{\"item\": \"minecraft:golden_hoe\", \"components\": {\"minecraft:enchantments\": {\"minecraft:sharpness\": 5}}}], " + attacks,
			"weapons/book", "{\"items\": [" + WeaponDraft.enchanted(book, Scripts.current().moves().ops()) + "], " + attacks).moves();
		helper.assertValueEqual("hoe", weapon(moves, plain), "without one");
		helper.assertValueEqual("sharp", weapon(moves, sharp), "sharpness 3");
		helper.assertValueEqual("sharper", weapon(moves, sharper), "sharpness 5 and unbreaking");
		helper.assertValueEqual("hoe", weapon(moves, burning), "another enchantment");
		helper.assertValueEqual("book", weapon(moves, book), "what the editor writes for a book");

		Scripts unknown = load(helper, "moves/slash", SLASH, "weapons/typo", "{\"items\": [{\"item\": \"minecraft:golden_hoe\", \"components\": {\"minecraft:enchantments\": {\"minecraft:sharpnes\": 1}}}], " + attacks);
		helper.assertValueEqual(List.of("weapons/typo items[0].components"), errors(unknown), "errors " + unknown.errors());
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void syncedFilesParseToTheSameWeapon(GameTestHelper helper) {
		Moves server = Scripts.current().moves();
		Moves client = Moves.load(server.files(), id -> true, id -> Map.of(), server.ops(), new ArrayList<>());
		ItemStack sword = new ItemStack(Items.IRON_SWORD);
		helper.assertValueEqual(server.weapon(sword, ItemStack.EMPTY), client.weapon(sword, ItemStack.EMPTY), "weapon");
		helper.assertValueEqual(server.move(id("slash")), client.move(id("slash")), "move");
		helper.assertValueEqual(server.files(), client.files(), "files");
		helper.succeed();
	}

	@GameTest(template = "empty", timeoutTicks = 100)
	public static void serverChecksMoveStarts(GameTestHelper helper) {
		Move slash = Scripts.current().moves().move(id("slash"));
		Move jab = Scripts.current().moves().move(id("jab"));
		Player spectator = helper.makeMockPlayer(GameType.SPECTATOR);
		spectator.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		helper.assertFalse(PlayerMoves.start(spectator, slash, 0, 1, 0), "spectator started a move");
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.getAttribute(Attributes.ATTACK_SPEED).setBaseValue(2.9);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
		helper.assertFalse(PlayerMoves.start(player, slash, 0, 1, 0), "started with a stick");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		helper.assertFalse(PlayerMoves.start(player, slash, 2, 1, 0), "index past the combo list");
		helper.assertFalse(PlayerMoves.start(player, jab, 1, 1, 0), "finisher without the first step");
		helper.assertTrue(PlayerMoves.start(player, slash, 0, 1, 0), "first step");
		helper.assertFalse(PlayerMoves.start(player, jab, 1, 2, 0), "started during the windup");
		for (int i = 0; i < 10; i++) PlayerMoves.tick(player);
		helper.assertTrue(PlayerMoves.timeline(player).phase() == slash.phases().get(0), "ticked on the tick it started");
		helper.runAfterDelay(1, () -> {
			for (int i = 0; i < 7; i++) PlayerMoves.tick(player);
			helper.assertFalse(PlayerMoves.start(player, jab, 1, 3, 0), "started 3 ticks before the combo window");
			PlayerMoves.tick(player);
			helper.assertFalse(PlayerMoves.key(player, slash, 2, 3, 0), "slash chained into itself past its cooldown");
			helper.assertTrue(PlayerMoves.start(player, jab, 1, 3, 0), "next step 2 ticks before the combo window");
		});
		helper.runAfterDelay(2, () -> {
			for (int i = 0; i < 40; i++) PlayerMoves.tick(player);
			helper.assertTrue(PlayerMoves.timeline(player) == null, "move never ended");
			helper.assertFalse(PlayerMoves.start(player, slash, 0, 4, 0), "started on cooldown");
		});
		helper.runAfterDelay(33, () -> {
			helper.assertTrue(PlayerMoves.start(player, slash, 0, 5, 0), "cooldown never ended");
			PlayerMoves.forget(player);
			Animator.forget(player);
			helper.succeed();
		});
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void serverChecksBranches(GameTestHelper helper) {
		Move charge = Scripts.current().moves().move(id("charge"));
		Move jab = Scripts.current().moves().move(id("jab"));
		Move slash = Scripts.current().moves().move(id("slash"));
		helper.assertTrue(charge != null, "charge didn't load: " + Scripts.current().errors());
		List<Player> players = new ArrayList<>();
		for (int i = 0; i < 3; i++) {
			Player player = helper.makeMockPlayer(GameType.SURVIVAL);
			player.moveTo(helper.absoluteVec(new Vec3(2.5, 0, 1.5)), 0, 0);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_HOE));
			helper.assertTrue(PlayerMoves.start(player, charge, 0, 1, 0), "charge didn't start");
			players.add(player);
		}
		Player clicker = players.get(0), hitter = players.get(1), stopper = players.get(2);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(2.5, 0, 3));
		helper.assertFalse(PlayerMoves.branch(clicker, 7, 0, 0, 2, 0), "branch from the wrong run");
		helper.assertFalse(PlayerMoves.branch(clicker, 1, 0, 5, 2, 0), "branch past the list");
		helper.assertFalse(PlayerMoves.branch(stopper, 0, 0, 0, 2, 0), "weapon branch during the windup");
		helper.assertTrue(PlayerMoves.branch(stopper, 1, 0, 1, 2, 0), "stop branch");
		helper.assertTrue(PlayerMoves.timeline(stopper) == null, "stop didn't end the run");
		helper.assertTrue(PlayerMoves.branch(stopper, 0, 0, 0, 3, 0), "weapon branch");
		helper.assertTrue(PlayerMoves.timeline(stopper).move() == jab, "weapon branch didn't start jab");
		helper.runAfterDelay(1, () -> {
			for (int i = 0; i < 5; i++) PlayerMoves.tick(clicker);
			helper.assertTrue(PlayerMoves.branch(clicker, 1, 0, 0, 2, 0), "click branch mid windup");
			helper.assertTrue(PlayerMoves.timeline(clicker).move() == jab, "click branch didn't start jab");
			for (int i = 0; i < 10; i++) PlayerMoves.tick(hitter);
			PlayerMoves.hit(hitter, 1, 1, List.of(zombie.getId()));
			for (int i = 0; i < 4; i++) PlayerMoves.tick(hitter);
			helper.assertFalse(PlayerMoves.branch(hitter, 1, 0, 0, 2, 0), "branch on a phase that isn't near");
			helper.assertTrue(PlayerMoves.branch(hitter, 1, 1, 0, 2, 0), "hit branch after its phase ended");
			helper.assertTrue(PlayerMoves.timeline(hitter).move() == jab, "hit branch didn't start jab");
		});
		helper.runAfterDelay(2, () -> {
			for (int i = 0; i < 3; i++) PlayerMoves.tick(clicker);
			helper.assertTrue(PlayerMoves.timeline(clicker) == null, "jab never ended");
			helper.assertTrue(PlayerMoves.start(clicker, slash, 1, 3, 0), "branch lost the combo step");
			for (Player player : players) {
				PlayerMoves.forget(player);
				Animator.forget(player);
			}
			helper.succeed();
		});
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void branchesNeedTheirWindowAndHits(GameTestHelper helper) {
		Move charge = Scripts.current().moves().move(id("charge"));
		Move jab = Scripts.current().moves().move(id("jab"));
		List<Player> players = new ArrayList<>();
		for (int i = 0; i < 2; i++) {
			Player player = helper.makeMockPlayer(GameType.SURVIVAL);
			player.moveTo(helper.absoluteVec(new Vec3(2.5, 0, 1.5)), 0, 0);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_HOE));
			players.add(player);
		}
		Player refused = players.get(0), hitter = players.get(1);
		int first = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(2.5, 0, 3)).getId(), second = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(3.5, 0, 3)).getId();
		PlayerMoves.play(refused, Scripts.current().moves().move(id("slash")));
		PlayerMoves.stop(refused);
		helper.assertTrue(PlayerMoves.start(refused, charge, 0, 1, 1), "charge didn't start");
		helper.assertFalse(PlayerMoves.branch(refused, 1, 0, 2, 2, 1), "branch into a move on cooldown");
		helper.assertTrue(PlayerMoves.timeline(refused) != null, "branch into a move on cooldown ended the run");
		helper.assertFalse(PlayerMoves.branch(refused, 1, 0, 0, 2, 1), "click branch before its window");
		helper.assertTrue(PlayerMoves.timeline(refused) != null, "refused branch ended the run");

		helper.assertTrue(PlayerMoves.play(hitter, jab), "jab didn't start");
		PlayerMoves.hit(hitter, -1, 0, List.of(first));
		helper.runAfterDelay(1, () -> {
			for (int i = 0; i < 11; i++) PlayerMoves.tick(refused);
			helper.assertFalse(PlayerMoves.start(refused, charge, 0, 3, 1), "refused branch skipped the rest of the attack");
			for (int i = 0; i < 7; i++) PlayerMoves.tick(refused);
			helper.assertTrue(PlayerMoves.start(refused, charge, 0, 4, 1), "nothing started once the attack was over");

			for (int i = 0; i < 3; i++) PlayerMoves.tick(hitter);
			helper.assertFalse(PlayerMoves.branch(hitter, 0, 0, 1, 3, 1), "branch for 2 hits after one");
			helper.assertTrue(PlayerMoves.play(hitter, jab), "second jab didn't start");
			PlayerMoves.hit(hitter, -2, 0, List.of(second));
		});
		helper.runAfterDelay(2, () -> {
			for (int i = 0; i < 3; i++) PlayerMoves.tick(hitter);
			helper.assertTrue(PlayerMoves.branch(hitter, 0, 0, 1, 4, 2), "branch for 2 hits after two");
			for (Player player : players) {
				PlayerMoves.forget(player);
				Animator.forget(player);
			}
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void scriptsSwapMovesMidHit(GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.moveTo(helper.absoluteVec(new Vec3(2.5, 0, 1.5)), 0, 0);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		int zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(2.5, 0, 3)).getId();
		helper.assertTrue(PlayerMoves.play(player, Scripts.current().moves().move(id("switch"))), "switch didn't start: " + Scripts.current().errors());
		PlayerMoves.hit(player, -1, 0, List.of(zombie));
		helper.assertValueEqual(id("named"), PlayerMoves.timeline(player).move().id(), "move after the hit script");
		DataStore.Entry named = PlatformHelper.getInstance().dataStore(player).get(DataKey.active(id("named_itself")));
		helper.assertTrue(named != null && (boolean) named.value(), "move_playing named the old move");
		PlayerMoves.forget(player);
		Animator.forget(player);
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void playStoppedByItsOwnScript(GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		PlayerMoves.play(player, Scripts.current().moves().move(id("quitter")));
		helper.assertTrue(PlayerMoves.timeline(player) == null, "quitter kept running: " + Scripts.current().errors());
		helper.assertTrue(PlayerMoves.start(player, Scripts.current().moves().move(id("slash")), 0, 1, 0), "it still counted as played");
		PlayerMoves.forget(player);
		Animator.forget(player);
		helper.succeed();
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void itemSwitchEndsTheMove(GameTestHelper helper) {
		Move slash = Scripts.current().moves().move(id("slash"));
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		helper.assertTrue(PlayerMoves.start(player, slash, 0, 1, 0), "first step");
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

	@GameTest(template = "empty")
	public static void keysStartTheirMove(GameTestHelper helper) {
		Move slash = Scripts.current().moves().move(id("slash"));
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		helper.assertFalse(PlayerMoves.key(player, slash, 1, 1, 0), "key 1 has no move");
		helper.assertTrue(PlayerMoves.key(player, slash, 2, 1, 0), "key 2");
		PlayerMoves.forget(player);
		Animator.forget(player);
		helper.succeed();
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void startsBeforeAPlayAreRejected(GameTestHelper helper) {
		Move slash = Scripts.current().moves().move(id("slash"));
		Move scripted = Scripts.current().moves().move(id("scripted"));
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		helper.assertTrue(PlayerMoves.play(player, scripted), "play didn't start");
		helper.runAfterDelay(1, () -> {
			for (int i = 0; i < 5; i++) PlayerMoves.tick(player);
			helper.assertTrue(PlayerMoves.timeline(player) == null, "played move didn't end");
			helper.assertFalse(PlayerMoves.start(player, slash, 0, 1, 0), "start sent before the play");
			helper.assertFalse(PlayerMoves.key(player, slash, 2, 1, 0), "key sent before the play");
			helper.assertTrue(PlayerMoves.start(player, slash, 0, 2, 1), "start that saw the play");
			PlayerMoves.forget(player);
			Animator.forget(player);
			helper.succeed();
		});
	}

	private static List<String> run(GameTestHelper helper, String command) {
		List<String> lines = new ArrayList<>();
		CommandSource output = new CommandSource() {
			@Override
			public void sendSystemMessage(Component message) {
				lines.add(message.getString());
			}

			@Override
			public boolean acceptsSuccess() {
				return true;
			}

			@Override
			public boolean acceptsFailure() {
				return true;
			}

			@Override
			public boolean shouldInformAdmins() {
				return false;
			}
		};
		MinecraftServer server = helper.getLevel().getServer();
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSource(output), command);
		return lines;
	}

	@GameTest(template = "empty")
	public static void movesCommandLists(GameTestHelper helper) {
		String weapons = String.join("\n", run(helper, "ucm moves"));
		helper.assertTrue(weapons.contains("ucmgametest:swords (priority 0): #minecraft:swords"), "no swords weapon in " + weapons);
		helper.assertTrue(weapons.contains("attacks: ucmgametest:slash, ucmgametest:jab") && weapons.contains("keys: 2 = ucmgametest:slash"), "swords moves missing in " + weapons);
		List<String> slash = run(helper, "ucm moves ucmgametest:slash");
		helper.assertValueEqual(List.of("ucmgametest:slash: 3 phases, cooldown 30, length attack_speed",
			"  1. windup: weight 1, animation ucmgametest:test.once, first_person model",
			"  2. swing: weight 1, hit arc, combo",
			"  3. recover: weight 2, combo"), slash, "slash");
		helper.assertValueEqual(List.of("ucmgametest:scripted: 2 phases, cooldown 0, length 5 ticks",
			"  1. charge: duration 3, scripts.start ucmgametest:phase_start, scripts.tick ucmgametest:phase_tick",
			"  2. strike: duration 2, hit sphere, scripts.hit ucmgametest:phase_hit"), run(helper, "ucm moves ucmgametest:scripted"), "scripted");
		helper.assertValueEqual(List.of("ucmgametest:jab: 1 phases, cooldown 0, length 3 ticks", "  1. jab: duration 3, hit sphere crit"), run(helper, "ucm moves ucmgametest:jab"), "jab");
		helper.assertValueEqual(List.of("No move ucmgametest:nope, it isn't loaded"), run(helper, "ucm moves ucmgametest:nope"), "unknown move");
		helper.succeed();
	}

	private static double count(Entity entity, String key) {
		DataStore.Entry entry = PlatformHelper.getInstance().dataStore(entity).get(DataKey.active(id(key)));
		return entry == null ? 0 : (double) entry.value();
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void phaseScriptsRun(GameTestHelper helper) {
		Move scripted = Scripts.current().moves().move(id("scripted"));
		helper.assertTrue(scripted != null, "scripted didn't load: " + Scripts.current().errors());
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.moveTo(helper.absoluteVec(new Vec3(2.5, 0, 1.5)), 0, 0);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(2.5, 0, 3));
		helper.assertTrue(PlayerMoves.play(player, scripted), "move didn't start");
		helper.assertValueEqual(1.0, count(player, "phase_starts"), "start on the first tick");
		helper.assertValueEqual(1.0, count(player, "phase_ticks"), "tick on the first tick");
		helper.runAfterDelay(1, () -> {
			PlayerMoves.tick(player);
			PlayerMoves.tick(player);
			helper.assertValueEqual(1.0, count(player, "phase_starts"), "start ran again mid phase");
			helper.assertValueEqual(3.0, count(player, "phase_ticks"), "ticks in charge");
			PlayerMoves.tick(player);
			helper.assertValueEqual(3.0, count(player, "phase_ticks"), "charge tick ran in strike");
			PlayerMoves.hit(player, -1, 1, List.of(zombie.getId(), zombie.getId()));
			helper.assertValueEqual(1.0, count(zombie, "phase_hits"), "hit script per target");
			helper.assertValueEqual(0.0, count(player, "phase_hits"), "hit script stored on $this, not $target");
			PlayerMoves.tick(player);
			PlayerMoves.tick(player);
			helper.assertTrue(PlayerMoves.timeline(player) == null, "move didn't end");

			helper.assertTrue(PlayerMoves.play(player, scripted), "second run didn't start");
			helper.assertValueEqual(2.0, count(player, "phase_starts"), "start of the second run");
		});
		helper.runAfterDelay(2, () -> {
			PlayerMoves.tick(player);
			double ticks = count(player, "phase_ticks");
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
			PlayerMoves.tick(player);
			helper.assertTrue(PlayerMoves.timeline(player) == null, "item switch didn't cancel");
			for (int i = 0; i < 5; i++) PlayerMoves.tick(player);
			helper.assertValueEqual(ticks, count(player, "phase_ticks"), "tick script after cancel");
			PlayerMoves.forget(player);
			Animator.forget(player);
			helper.succeed();
		});
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void lastEventBeforeSameAnimation(GameTestHelper helper) {
		Move move = Scripts.current().moves().move(id("end_quits"));
		helper.assertTrue(move != null, "end_quits didn't load: " + Scripts.current().errors());
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		helper.assertTrue(PlayerMoves.play(player, move), "move didn't start");
		helper.runAfterDelay(10, () -> {
			for (int i = 0; i < 10; i++) PlayerMoves.tick(player);
			helper.assertValueEqual(1.0, count(player, "event_end"), "end event runs");
			helper.assertValueEqual(0.0, count(player, "phase_starts"), "second phase started");
			helper.assertTrue(PlayerMoves.timeline(player) == null, "move kept running");
			PlayerMoves.forget(player);
			Animator.forget(player);
			helper.succeed();
		});
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void lastEventRestartsMove(GameTestHelper helper) {
		Move move = Scripts.current().moves().move(id("end_again"));
		helper.assertTrue(move != null, "end_again didn't load: " + Scripts.current().errors());
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		helper.assertTrue(PlayerMoves.play(player, move), "move didn't start");
		helper.runAfterDelay(10, () -> {
			helper.assertValueEqual(1.0, count(player, "event_start"), "event at 0 in the first round");
			for (int i = 0; i < 10; i++) PlayerMoves.tick(player);
			helper.assertTrue(PlayerMoves.timeline(player) != null, "end event didn't start the move again");
		});
		helper.runAfterDelay(12, () -> {
			PlayerMoves.tick(player);
			helper.assertValueEqual(2.0, count(player, "event_start"), "event at 0 in the second round");
			helper.assertTrue(PlayerMoves.playing(player, move.id(), null), "second round stopped");
			PlayerMoves.forget(player);
			Animator.forget(player);
			helper.succeed();
		});
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void blockedHitsDontCount(GameTestHelper helper) {
		List<Player> players = new ArrayList<>();
		for (String move : List.of("scripted", "charge")) {
			Player player = helper.makeMockPlayer(GameType.SURVIVAL);
			player.moveTo(helper.absoluteVec(new Vec3(2.5, 0, 1.5)), 0, 0);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
			helper.assertTrue(PlayerMoves.play(player, Scripts.current().moves().move(id(move))), move + " didn't start");
			players.add(player);
		}
		Player scripter = players.get(0), charger = players.get(1);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(2.5, 0, 3));
		zombie.setInvulnerable(true);
		helper.runAfterDelay(1, () -> {
			for (int i = 0; i < 3; i++) PlayerMoves.tick(scripter);
			for (int i = 0; i < 10; i++) PlayerMoves.tick(charger);
			PlayerMoves.hit(scripter, -1, 1, List.of(zombie.getId()));
			PlayerMoves.hit(charger, -1, 1, List.of(zombie.getId()));
			helper.assertValueEqual(0.0, count(zombie, "phase_hits"), "hit script on an invulnerable target");
			helper.assertFalse(PlayerMoves.branch(charger, -1, 1, 0, 2, 1), "hit branch on an invulnerable target");
			helper.assertTrue(PlayerMoves.timeline(charger) != null, "refused hit branch ended the run");
			zombie.setInvulnerable(false);
			PlayerMoves.hit(scripter, -1, 1, List.of(zombie.getId()));
			helper.assertValueEqual(zombie.getMaxHealth(), zombie.getHealth(), "blocked target got a second try");
			for (Player player : players) {
				PlayerMoves.forget(player);
				Animator.forget(player);
			}
			helper.succeed();
		});
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void phaseSoundsPlayAtPhaseStart(GameTestHelper helper) {
		Scripts scripts = load(helper, "moves/loud", """
			{"phases": [{"name": "windup", "duration": 2, "sound": "ucmgametest:windup"},
				{"name": "strike", "duration": 1, "sound": {"id": "ucmgametest:strike", "volume": 0.5, "pitch": 1.5}}]}""", "moves/bad_sound", """
			{"phases": [{"name": "a", "duration": 2, "sound": 5}, {"name": "b", "duration": 2, "sound": {"volume": 1}},
				{"name": "c", "duration": 2, "sound": {"id": "ucmgametest:c", "pitch": 3, "loud": true}}]}""");
		helper.assertValueEqual(List.of("moves/bad_sound phases[0].sound", "moves/bad_sound phases[1].sound.id", "moves/bad_sound phases[2].sound.loud",
			"moves/bad_sound phases[2].sound.pitch"), errors(scripts), "errors " + scripts.errors());
		Move loud = scripts.moves().move(id("loud"));
		helper.assertTrue(loud != null, "loud didn't load");
		helper.assertValueEqual(new Move.Sound(loud.phases().get(1).sound().event(), 0.5f, 1.5f), loud.phases().get(1).sound(), "strike sound");

		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.moveTo(helper.absoluteVec(new Vec3(2.5, 0, 1.5)), 0, 0);
		SOUNDS.clear();
		helper.assertTrue(PlayerMoves.play(player, loud), "move didn't start");
		helper.assertValueEqual(List.of(id("windup")), played(), "sound on the first tick");
		helper.runAfterDelay(1, () -> {
			PlayerMoves.tick(player);
			helper.assertValueEqual(List.of(id("windup")), played(), "sound again mid phase");
			PlayerMoves.tick(player);
			helper.assertValueEqual(List.of(id("windup"), id("strike")), played(), "strike sound");
			PlayLevelSoundEvent.AtPosition strike = SOUNDS.get(1);
			helper.assertValueEqual(0.5f, strike.getNewVolume(), "volume");
			helper.assertValueEqual(1.5f, strike.getNewPitch(), "pitch");
			helper.assertTrue(strike.getPosition().distanceTo(player.position()) < 1e-6, "sound isn't at the mover");
			PlayerMoves.forget(player);
			Animator.forget(player);
			helper.succeed();
		});
	}

	private static List<ResourceLocation> played() {
		return SOUNDS.stream().map(event -> event.getSound().value().getLocation()).toList();
	}

	@GameTest(template = "empty")
	public static void phaseScriptParams(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/takes_number", """
			{"params": {"this": "number"}}""", "functions/takes_target", """
			{"params": {"this": "player", "target": "living"}}""", "functions/takes_mob", """
			{"params": {"target": "mob"}}""", "moves/bad", """
			{"phases": [{"name": "a", "duration": 2, "scripts": {"start": "ucmgametest:takes_number", "tick": "ucmgametest:takes_target", "hit": "ucmgametest:takes_mob"}}]}""", "moves/good", """
			{"phases": [{"name": "a", "duration": 2, "scripts": {"hit": "ucmgametest:takes_target"}}]}""");
		helper.assertValueEqual(List.of("moves/bad phases[0].scripts.hit", "moves/bad phases[0].scripts.start", "moves/bad phases[0].scripts.tick"), errors(scripts),
			"errors " + scripts.errors());
		helper.assertTrue(scripts.moves().move(id("good")) != null, "hit script with $this and $target didn't load");
		helper.succeed();
	}

	@GameTest(template = "empty", timeoutTicks = 60)
	public static void startMoveNode(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/start", """
			{"params": {"p": "player", "move": "string"}, "returns": "boolean", "value": {"type": "start_move", "of": "$p", "move": "$move"}}""", "functions/stunned", """
			{"params": {"e": "living"}, "returns": "boolean", "value": {"type": "is_stunned", "of": "$e"}}""");
		helper.assertTrue(scripts.errors().isEmpty(), "nodes didn't compile: " + scripts.errors());
		ScriptFunction start = scripts.function(id("start")), stunned = scripts.function(id("stunned"));

		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.getAttribute(Attributes.ATTACK_SPEED).setBaseValue(0.5);
		Connection connection = player.connection.getConnection();
		ChannelAttributes.getOrCreateCommonChannels(connection, ConnectionProtocol.PLAY).add(MovePlayPayload.TYPE.id());
		try {
			start.invoke(new Ctx(0, 100_000), player, "ucmgametest:nope");
			helper.fail("unknown move didn't error");
		} catch (ScriptException e) {
			helper.assertTrue(e.getMessage().contains("unknown attack"), e.getMessage());
		}
		helper.assertValueEqual(true, start.invoke(new Ctx(0, 100_000), player, "ucmgametest:slash"), "slash didn't start");
		helper.assertValueEqual(id("slash"), PlayerMoves.timeline(player).move().id(), "server timeline");
		List<MovePlayPayload> sent = new ArrayList<>();
		for (Object message : ((EmbeddedChannel) connection.channel()).outboundMessages()) {
			if (message instanceof ClientboundCustomPayloadPacket packet && packet.payload() instanceof MovePlayPayload play) sent.add(play);
		}
		helper.assertValueEqual(List.of(new MovePlayPayload(id("slash"), 1)), sent, "client wasn't told");

		Player cooling = helper.makeMockPlayer(GameType.SURVIVAL);
		helper.assertValueEqual(true, start.invoke(new Ctx(0, 100_000), cooling, "ucmgametest:slash"), "slash didn't start without a weapon");
		Player stunnedPlayer = helper.makeMockPlayer(GameType.SURVIVAL);
		Hits.stun(stunnedPlayer, 20);
		helper.assertValueEqual(false, start.invoke(new Ctx(0, 100_000), stunnedPlayer, "ucmgametest:slash"), "stunned player started a move");
		helper.assertValueEqual(true, stunned.invoke(new Ctx(0, 100_000), stunnedPlayer), "is_stunned on a stunned player");

		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		helper.assertValueEqual(false, stunned.invoke(new Ctx(0, 100_000), zombie), "is_stunned before a hit");
		Hits.stun(zombie, 3);
		helper.assertValueEqual(true, stunned.invoke(new Ctx(0, 100_000), zombie), "is_stunned during hitstun");
		helper.runAfterDelay(1, () -> {
			helper.assertValueEqual(false, start.invoke(new Ctx(0, 100_000), player, "ucmgametest:slash"), "started during the windup");
			for (int i = 0; i < 10; i++) PlayerMoves.tick(cooling);
		});
		helper.runAfterDelay(2, () -> {
			for (int i = 0; i < 10; i++) PlayerMoves.tick(cooling);
			helper.assertTrue(PlayerMoves.timeline(cooling) == null, "slash never ended");
			helper.assertValueEqual(false, start.invoke(new Ctx(0, 100_000), cooling, "ucmgametest:slash"), "started on cooldown");
		});
		helper.runAfterDelay(5, () -> {
			helper.assertValueEqual(false, stunned.invoke(new Ctx(0, 100_000), zombie), "is_stunned after hitstun");
			for (Player p : List.of(player, cooling, stunnedPlayer)) {
				PlayerMoves.forget(p);
				Animator.forget(p);
			}
			helper.getLevel().getServer().getPlayerList().remove(player);
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void forceAndStopMove(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/force", """
			{"params": {"p": "player", "move": "string", "force": "boolean"}, "returns": "boolean", "value": {"type": "start_move", "of": "$p", "move": "$move", "force": "$force"}}""", "functions/stop", """
			{"params": {"p": "player"}, "body": [{"type": "stop_move", "of": "$p"}]}""", "functions/playing", """
			{"params": {"p": "player"}, "returns": "boolean", "value": {"type": "move_playing", "of": "$p"}}""", "functions/playing_phase", """
			{"params": {"p": "player", "move": "string", "phase": "string"}, "returns": "boolean", "value": {"type": "move_playing", "of": "$p", "move": "$move", "phase": "$phase"}}""");
		helper.assertTrue(scripts.errors().isEmpty(), "nodes didn't compile: " + scripts.errors());
		ScriptFunction start = scripts.function(id("force")), stop = scripts.function(id("stop")), playing = scripts.function(id("playing")), phase = scripts.function(id("playing_phase"));

		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.getAttribute(Attributes.ATTACK_SPEED).setBaseValue(0.5);
		Connection connection = player.connection.getConnection();
		ChannelAttributes.getOrCreateCommonChannels(connection, ConnectionProtocol.PLAY).add(MovePlayPayload.TYPE.id());
		ChannelAttributes.getOrCreateCommonChannels(connection, ConnectionProtocol.PLAY).add(MoveCancelPayload.TYPE.id());
		helper.assertValueEqual(true, start.invoke(new Ctx(0, 100_000), player, "ucmgametest:slash", false), "slash didn't start");
		helper.assertValueEqual(true, phase.invoke(new Ctx(0, 100_000), player, "ucmgametest:slash", "windup"), "slash windup isn't playing");
		helper.assertValueEqual(false, phase.invoke(new Ctx(0, 100_000), player, "ucmgametest:slash", "swing"), "slash already swinging");
		helper.runAfterDelay(1, () -> {
			helper.assertValueEqual(false, start.invoke(new Ctx(0, 100_000), player, "ucmgametest:jab", false), "jab started mid swing");
			helper.assertValueEqual(true, phase.invoke(new Ctx(0, 100_000), player, "ucmgametest:slash", "windup"), "slash got dropped");
			helper.assertValueEqual(true, start.invoke(new Ctx(0, 100_000), player, "ucmgametest:jab", true), "force didn't start jab");
			helper.assertValueEqual(true, phase.invoke(new Ctx(0, 100_000), player, "ucmgametest:jab", "jab"), "jab isn't playing");
			helper.assertValueEqual(false, phase.invoke(new Ctx(0, 100_000), player, "ucmgametest:slash", "windup"), "slash still playing");
			stop.invoke(new Ctx(0, 100_000), player);
			stop.invoke(new Ctx(0, 100_000), player);
			helper.assertValueEqual(false, playing.invoke(new Ctx(0, 100_000), player), "still playing after stop_move");
			List<MoveCancelPayload> sent = new ArrayList<>();
			// the server holds packets back while it ticks
			((EmbeddedChannel) connection.channel()).flushOutbound();
			for (Object message : ((EmbeddedChannel) connection.channel()).outboundMessages()) {
				if (message instanceof ClientboundCustomPayloadPacket packet && packet.payload() instanceof MoveCancelPayload cancel) sent.add(cancel);
			}
			helper.assertValueEqual(List.of(new MoveCancelPayload(-2, 0)), sent, "client wasn't told to drop it");
			helper.assertValueEqual(false, start.invoke(new Ctx(0, 100_000), player, "ucmgametest:slash", true), "force skipped the cooldown");
			PlayerMoves.forget(player);
			Animator.forget(player);
			helper.getLevel().getServer().getPlayerList().remove(player);
			helper.succeed();
		});
	}
}
