package com.alexander.ucm.gametest;

import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.attack.Attack;
import com.alexander.ucm.attack.PlayerAttacks;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.store.DataKey;
import com.alexander.ucm.store.DataStore;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.commands.CommandSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class MoveTests {

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	static Scripts load(GameTestHelper helper, String... pathsAndJson) {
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
	public static void firstPersonCompanion(GameTestHelper helper) {
		String play = """
			{"params": {"e": "living"}, "body": [{"type": "play_animation", "of": "$e", "animation": "ucmgametest:test.loop", "first_person": %s}]}""";
		Scripts scripts = load(helper, "functions/vanilla", play.formatted("\"vanilla\""), "functions/model", play.formatted("\"model\""),
			"functions/known", play.formatted("\"ucmgametest:test.once\""), "functions/own", play.formatted("{\"model\": \"ucmgametest:test.once\"}"),
			"functions/word", play.formatted("\"hands\""), "functions/unknown", play.formatted("\"ucmgametest:nope\""),
			"functions/own_unknown", play.formatted("{\"model\": \"ucmgametest:nope\"}"), "functions/same", play.formatted("\"ucmgametest:test.loop\""),
			"functions/bad", play.formatted("4"), "functions/own_empty", play.formatted("{}"),
			"functions/own_key", play.formatted("{\"model\": \"ucmgametest:test.once\", \"hands\": 1}"));
		helper.assertValueEqual(List.of("functions/bad body[0].first_person", "functions/own_empty body[0].first_person", "functions/own_key body[0].first_person"),
			errors(scripts), "errors " + scripts.errors());
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		scripts.function(id("vanilla")).invoke(new Ctx(0, 100_000), zombie);
		Playing vanilla = Animator.active(zombie).get(0);
		helper.assertTrue(vanilla.firstPerson() == null && !vanilla.model(), "vanilla playing " + vanilla);
		scripts.function(id("model")).invoke(new Ctx(0, 100_000), zombie);
		Playing model = Animator.active(zombie).get(0);
		helper.assertTrue(model.firstPerson() == null && model.model(), "model playing " + model);
		scripts.function(id("own")).invoke(new Ctx(0, 100_000), zombie);
		Playing own = Animator.active(zombie).get(0);
		helper.assertTrue(own.model() && id("test.once").equals(own.firstPerson()) && id("test.loop").equals(own.animation().id()), "own version playing " + own);
		scripts.function(id("known")).invoke(new Ctx(0, 100_000), zombie);
		Playing known = Animator.active(zombie).get(0);
		helper.assertValueEqual(id("test.once"), known.firstPerson(), "first_person id");
		helper.assertTrue(!known.model(), "known id set model");
		for (String name : List.of("word", "unknown", "own_unknown", "same")) {
			try {
				scripts.function(id(name)).invoke(new Ctx(0, 100_000), zombie);
				helper.fail(name + " played");
			} catch (ScriptException e) {
				helper.assertTrue(e.getMessage().contains(name.equals("same") ? "same as animation" : "unknown animation"), name + " says why: " + e.getMessage());
			}
		}
		helper.assertTrue(new Playing(Scripts.current().animation(id("test.once")), 0, 1, 0, 0, id("test.once"), false, false, 0).firstPersonOnly(), "companion as the animation isn't first person only");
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
		Scripts scripts = load(helper, "weapons/swords", """
			{"items": ["#minecraft:swords"]}""", "weapons/diamond", """
			{"items": ["minecraft:diamond_sword"], "priority": 5}""", "weapons/low", """
			{"items": ["minecraft:diamond_sword", "minecraft:stick"], "priority": -1}""");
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
		Moves moves = load(helper, "weapons/heavy", """
			{"items": ["minecraft:netherite_axe"], "two_handed": true}""", "weapons/axe", """
			{"items": ["#minecraft:axes"], "priority": -1}""", "weapons/dual", """
			{"parent": "ucmgametest:axe", "offhand": ["#minecraft:axes"]}""").moves();
		ItemStack axe = new ItemStack(Items.IRON_AXE);
		helper.assertValueEqual("dual", moves.weapon(axe, new ItemStack(Items.STONE_AXE)).id().getPath(), "two small axes");
		helper.assertValueEqual("axe", moves.weapon(axe, new ItemStack(Items.NETHERITE_AXE)).id().getPath(), "a two handed one in the off hand");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void tieIsAnError(GameTestHelper helper) {
		Scripts scripts = load(helper, "weapons/swords", """
			{"items": ["#minecraft:swords"]}""", "weapons/iron", """
			{"items": ["minecraft:iron_sword"]}""");
		scripts.moves().checkTies();
		helper.assertValueEqual(List.of("weapons/swords priority"), errors(scripts), "errors " + scripts.errors());
		String message = scripts.errors().get(0).message();
		helper.assertTrue(message.startsWith("ties with ucmgametest:weapons/iron for minecraft:iron_sword"), "tie message: " + message);
		helper.assertValueEqual("iron", weapon(scripts.moves(), new ItemStack(Items.IRON_SWORD)), "first file wins the tie");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void attackListIsAnError(GameTestHelper helper) {
		Scripts scripts = load(helper, "weapons/listed", """
			{"items": ["minecraft:apple"], "attacks": ["ucmgametest:slash"]}""");
		helper.assertValueEqual(List.of("weapons/listed attacks"), errors(scripts), "errors " + scripts.errors());
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void moveFilesAreSkipped(GameTestHelper helper) {
		Scripts scripts = load(helper, "moves/x", "{\"phases\": []}", "weapons/stick", "{\"items\": [\"minecraft:stick\"]}");
		helper.assertValueEqual(List.of(), errors(scripts), "errors " + scripts.errors());
		helper.assertValueEqual(Set.of(id("weapons/stick")), scripts.moves().files().keySet(), "files");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void unknownTagIsAnError(GameTestHelper helper) {
		Scripts scripts = load(helper, "weapons/tagged", """
			{"items": ["#ucmgametest:nope"]}""");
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
		Moves moves = load(helper, "weapons/hoe", "{\"items\": [\"minecraft:golden_hoe\"]}",
			"weapons/sharp", "{\"items\": [{\"item\": \"minecraft:golden_hoe\", \"components\": {\"minecraft:enchantments\": {\"minecraft:sharpness\": 1}}}]}",
			"weapons/sharper", "{\"items\": [{\"item\": \"minecraft:golden_hoe\", \"components\": {\"minecraft:enchantments\": {\"minecraft:sharpness\": 5}}}]}",
			"weapons/book", "{\"items\": [{\"item\": \"minecraft:enchanted_book\", \"components\": {\"minecraft:stored_enchantments\": {\"levels\": {\"minecraft:mending\": 1}}}}]}").moves();
		helper.assertValueEqual("hoe", weapon(moves, plain), "without one");
		helper.assertValueEqual("sharp", weapon(moves, sharp), "sharpness 3");
		helper.assertValueEqual("sharper", weapon(moves, sharper), "sharpness 5 and unbreaking");
		helper.assertValueEqual("hoe", weapon(moves, burning), "another enchantment");
		helper.assertValueEqual("book", weapon(moves, book), "what the editor writes for a book");

		Scripts unknown = load(helper, "weapons/typo", "{\"items\": [{\"item\": \"minecraft:golden_hoe\", \"components\": {\"minecraft:enchantments\": {\"minecraft:sharpnes\": 1}}}]}");
		helper.assertValueEqual(List.of("weapons/typo items[0].components"), errors(unknown), "errors " + unknown.errors());
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void syncedFilesParseToTheSameWeapon(GameTestHelper helper) {
		Moves server = Scripts.current().moves();
		Moves client = Moves.load(server.files(), server.ops(), new ArrayList<>());
		ItemStack sword = new ItemStack(Items.IRON_SWORD);
		helper.assertValueEqual(server.weapon(sword, ItemStack.EMPTY), client.weapon(sword, ItemStack.EMPTY), "weapon");
		helper.assertValueEqual(server.files(), client.files(), "files");
		helper.succeed();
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

	private static double count(Entity entity, String key) {
		DataStore.Entry entry = PlatformHelper.getInstance().dataStore(entity).get(DataKey.active(id(key)));
		return entry == null ? 0 : (double) entry.value();
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void lastEventRestartsMove(GameTestHelper helper) {
		Attack attack = Scripts.current().attacks().attack(id("again"));
		helper.assertTrue(attack != null, "again didn't load: " + Scripts.current().errors());
		ServerPlayer player = AttackFileTests.player(helper);
		helper.assertTrue(PlayerAttacks.play(player, attack, false), "attack didn't start");
		AttackFileTests.steps(helper, player, Map.of(5, () -> helper.assertValueEqual(1.0, count(player, "event_start"), "event at 0 in the first round"), 12, () -> {
			helper.assertValueEqual(2.0, count(player, "event_start"), "event at 0 in the second round");
			helper.assertTrue(PlayerAttacks.playing(player, id("again")), "second round stopped");
		}));
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void blockedHitsDontCount(GameTestHelper helper) {
		ServerPlayer player = AttackFileTests.player(helper);
		// a creative player's hits get through
		player.setGameMode(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREEZE_ROD));
		player.moveTo(helper.absoluteVec(new Vec3(3.5, 0, 0.5)), 0, 0);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 3, 0, 1);
		pig.setInvulnerable(true);
		AttackFileTests.request(player, "swing", 1);
		AttackFileTests.steps(helper, player, Map.of(3, () -> {
			Animator.hit(player, id("attack.swing"), 1, 0, List.of(pig.getId()));
			helper.assertValueEqual(List.of(), AttackFileTests.landed(player), "told about a hit on an invulnerable target");
			pig.setInvulnerable(false);
			Animator.hit(player, id("attack.swing"), 1, 0, List.of(pig.getId()));
			helper.assertValueEqual(pig.getMaxHealth(), pig.getHealth(), "blocked target got a second try");
			AttackFileTests.request(player, "swing_hit", 2);
			helper.assertValueEqual(List.of(2, 1), AttackFileTests.refused(player), "swing_hit after a blocked hit");
		}));
	}
}
