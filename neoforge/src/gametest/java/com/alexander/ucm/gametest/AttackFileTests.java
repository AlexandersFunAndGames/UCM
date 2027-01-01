package com.alexander.ucm.gametest;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.attack.Attack;
import com.alexander.ucm.attack.Attacks;
import com.alexander.ucm.attack.PlayerAttacks;
import com.alexander.ucm.data.ScriptReloadListener;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.Strike;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.neoforge.AttackCancelPayload;
import com.alexander.ucm.neoforge.AttackLandedPayload;
import com.alexander.ucm.neoforge.AttackPlayPayload;
import com.alexander.ucm.neoforge.AttackValuesPayload;
import com.alexander.ucm.neoforge.StunPayload;
import com.google.common.util.concurrent.Uninterruptibles;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.Util;
import net.minecraft.commands.CommandSource;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.ChannelAttributes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

// the pack's slash is 20 ticks with a combo window from tick 10, poke is 4 ticks
@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class AttackFileTests {
	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	private static Scripts load(GameTestHelper helper, String... pathsAndJson) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		for (int i = 0; i < pathsAndJson.length; i += 2) files.put(id(pathsAndJson[i]), JsonParser.parseString(pathsAndJson[i + 1]));
		return Scripts.load(files, Side.SERVER, helper.getLevel().registryAccess());
	}

	static ServerPlayer player(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		ChannelAttributes.getOrCreateCommonChannels(player.connection.getConnection(),
			ConnectionProtocol.PLAY).addAll(List.of(AttackCancelPayload.TYPE.id(), AttackPlayPayload.TYPE.id(), AttackLandedPayload.TYPE.id(),
			AttackValuesPayload.TYPE.id(), StunPayload.TYPE.id()));
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BLAZE_ROD));
		return player;
	}

	static void request(ServerPlayer player, String attack, int sequence) {
		PlayerAttacks.request(player, id(attack), sequence, 0, 0);
	}

	// nobody ticks a mock player, each step runs right after its tick and the last step ends the test
	static void steps(GameTestHelper helper, ServerPlayer player, Map<Integer, Runnable> steps) {
		int last = steps.keySet().stream().mapToInt(Integer::intValue).max().orElseThrow();
		for (int i = 1; i <= last; i++) {
			int tick = i;
			helper.runAfterDelay(tick, () -> {
				PlayerAttacks.tick(player);
				steps.getOrDefault(tick, () -> {}).run();
				if (tick < last) return;
				PlayerAttacks.forget(player);
				Animator.forget(player);
				helper.getLevel().getServer().getPlayerList().remove(player);
				helper.succeed();
			});
		}
	}

	static List<Integer> refused(ServerPlayer player) {
		Connection connection = player.connection.getConnection();
		// the server holds packets back while it ticks
		((EmbeddedChannel) connection.channel()).flushOutbound();
		List<Integer> refused = new ArrayList<>();
		for (Object message : ((EmbeddedChannel) connection.channel()).outboundMessages()) {
			if (message instanceof ClientboundCustomPayloadPacket packet
				&& packet.payload() instanceof AttackCancelPayload cancel) refused.add(cancel.sequence());
		}
		return refused;
	}

	static List<AttackPlayPayload> started(ServerPlayer player) {
		Connection connection = player.connection.getConnection();
		((EmbeddedChannel) connection.channel()).flushOutbound();
		List<AttackPlayPayload> started = new ArrayList<>();
		for (Object message : ((EmbeddedChannel) connection.channel()).outboundMessages()) {
			if (message instanceof ClientboundCustomPayloadPacket packet && packet.payload() instanceof AttackPlayPayload play) started.add(play);
		}
		return started;
	}

	static List<Integer> landed(ServerPlayer player) {
		Connection connection = player.connection.getConnection();
		((EmbeddedChannel) connection.channel()).flushOutbound();
		List<Integer> landed = new ArrayList<>();
		for (Object message : ((EmbeddedChannel) connection.channel()).outboundMessages()) {
			if (message instanceof ClientboundCustomPayloadPacket packet
				&& packet.payload() instanceof AttackLandedPayload hit) landed.add(hit.sequence());
		}
		return landed;
	}

	static String playing(ServerPlayer player) {
		return Animator.active(player).stream().map(playing -> playing.animation().id().getPath() + " " + playing.number()).toList().toString();
	}

	@GameTest(template = "empty")
	public static void theServerChecksARequest(GameTestHelper helper) {
		helper.assertTrue(Scripts.current().attacks().attacks().size() >= 4, "attacks didn't load: " + Scripts.current().errors());
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
		request(player, "slash_1", 1);
		helper.assertValueEqual(List.of(1), refused(player), "refused with a stick");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BLAZE_ROD));
		request(player, "slash_2", 2);
		helper.assertValueEqual(List.of(1, 2), refused(player), "refused with no window open");
		request(player, "dash", 3);
		helper.assertValueEqual(List.of(1, 2), refused(player), "can_start didn't get its wait");
		steps(helper, player, Map.of(3, () -> {
			helper.assertValueEqual(List.of(1, 2, 3), refused(player), "refused once can_start stayed false");
			request(player, "dash", 4);
			player.setSprinting(true);
			helper.assertValueEqual("[]", playing(player), "playing before can_start said yes");
		}, 4, () -> {
			helper.assertValueEqual("[attack.poke 4]", playing(player), "playing once can_start turned true");
		}, 10, () -> {
			request(player, "slash_1", 5);
			helper.assertValueEqual(1.0, GoalTests.count(player, "attack_starts"), "start actions");
			helper.assertValueEqual("[attack.slash 5]", playing(player), "playing slash_1");
			PlayerAttacks.forget(player);
			Animator.forget(player);
			Hits.stun(player, 20);
			request(player, "slash_1", 6);
			helper.assertValueEqual(List.of(1, 2, 3, 6), refused(player), "refused while stunned");
		}));
	}

	@GameTest(template = "empty")
	public static void aWeaponWithoutListsTakesAttackFiles(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BAMBOO));
		request(player, "bamboo", 1);
		helper.assertValueEqual("[attack.slash 1]", playing(player), "playing with a weapon that has no lists");
		Moves moves = Scripts.current().moves();
		Weapon weapon = moves.weapon(player);
		helper.assertTrue(weapon != null && weapon.id().equals(id("listless")), "weapon while it runs: " + weapon);
		helper.assertTrue(moves.twoHanded(player), "not two handed while it runs");
		Map<Where, Animation> spots = new HashMap<>();
		Animations.load(Scripts.current().animationFiles(), new ArrayList<>(), new HashMap<>(), spots);
		Move.Hit hit = HitboxRow.load(Scripts.current().animationFiles(), spots).get(id("hits.cut")).getFirst().hit();
		helper.assertValueEqual(5F, Hits.reach(player, weapon, hit), "blade reach");
		steps(helper, player, Map.of(1, () -> helper.assertValueEqual(List.of(), refused(player), "refused")));
	}

	@GameTest(template = "empty")
	public static void namedAttacksAreListedForTheirItem(GameTestHelper helper) {
		Attacks attacks = Attacks.load(Map.of(
			id("attacks/named"), JsonParser.parseString("""
				{"name": "Lunge", "holding": ["minecraft:bamboo"]}"""),
			id("attacks/unnamed"), JsonParser.parseString("""
				{"holding": ["minecraft:bamboo"]}"""),
			id("attacks/any_item"), JsonParser.parseString("""
				{"name": "Kick"}""")), helper.getLevel().registryAccess());
		helper.assertValueEqual(List.of(id("named")), attacks.listed(new ItemStack(Items.BAMBOO)).stream().map(Attack::id).toList(), "listed for bamboo");
		helper.assertValueEqual(List.of(), attacks.listed(new ItemStack(Items.BONE)), "listed for a bone");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void listedAttacksFollowWhatTheItemIs(GameTestHelper helper) {
		String style = """
			{"type": "equals", "a": {"type": "nbt_text", "nbt": {"type": "item_nbt", "stack": {"type": "held_item", "of": "$this"}}, "path": "style"}, "b": "storm"}""";
		String sneaking = """
			{"type": "get", "property": "is_sneaking", "of": "$this"}""";
		Attacks attacks = Attacks.load(Map.of(
			id("attacks/styled"), JsonParser.parseString("""
				{"name": "Styled", "input": "key_1", "holding": ["minecraft:bamboo"], "can_start": %s}""".formatted(style)),
			id("attacks/both"), JsonParser.parseString("""
				{"name": "Both", "input": "use", "holding": ["minecraft:bamboo"], "can_start": {"type": "and", "a": %s, "b": %s}}""".formatted(sneaking, style)),
			id("attacks/sneaking"), JsonParser.parseString("""
				{"name": "Sneaking", "input": "click", "holding": ["minecraft:bamboo"], "can_start": %s}""".formatted(sneaking)),
			id("attacks/follow"), JsonParser.parseString("""
				{"name": "A Follow", "input": "click", "after": ["ucmgametest:sneaking"], "holding": ["minecraft:bamboo"]}"""),
			id("attacks/last"), JsonParser.parseString("""
				{"name": "A Finisher", "input": "click", "after": ["ucmgametest:follow"], "holding": ["minecraft:bamboo"]}"""),
			id("attacks/script"), JsonParser.parseString("""
				{"name": "Script", "holding": ["minecraft:bamboo"]}"""),
			id("attacks/state"), JsonParser.parseString("""
				{"name": "State", "holding": ["minecraft:bamboo"], "can_start": {"type": "or", "a": {"type": "has_state", "state": "ucmgametest:raging"}, "b": %s}}""".formatted(style))), helper.getLevel().registryAccess());
		ItemStack plain = new ItemStack(Items.BAMBOO), storm = plain.copy();
		CustomData.update(DataComponents.CUSTOM_DATA, storm, tag -> tag.putString("style", "storm"));
		helper.assertValueEqual(List.of(id("sneaking"), id("script"), id("state"), id("follow"), id("last")), attacks.listed(plain).stream().map(Attack::id).toList(), "listed for a plain one");
		helper.assertValueEqual(List.of(id("sneaking"), id("both"), id("styled"), id("script"), id("state"), id("follow"), id("last")),
			attacks.listed(storm).stream().map(Attack::id).toList(), "listed for the styled one");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void replacedAttacksAreNotListed(GameTestHelper helper) {
		String file = """
			{"name": "%s", "input": "%s", "priority": %s, "holding": ["minecraft:bamboo"]%s}""";
		String style = """
			, "can_start": {"type": "equals", "a": {"type": "nbt_text", "nbt": {"type": "item_nbt", "stack": {"type": "held_item", "of": "$this"}}, "path": "style"}, "b": "storm"}""";
		String sneaking = """
			, "can_start": {"type": "get", "property": "is_sneaking", "of": "$this"}""";
		Attacks attacks = Attacks.load(Map.of(
			id("attacks/whip"), JsonParser.parseString(file.formatted("Whip", "key_1", 0, "")),
			id("attacks/eye"), JsonParser.parseString(file.formatted("Eye", "key_1", 50, ", \"cooldown\": 20" + style)),
			id("attacks/second"), JsonParser.parseString(file.formatted("Second", "click", 0, ", \"after\": [\"ucmgametest:whip\"]")),
			id("attacks/third"), JsonParser.parseString(file.formatted("Third", "click", 0, ", \"after\": [\"ucmgametest:second\"]")),
			id("attacks/kick"), JsonParser.parseString(file.formatted("Kick", "use", 0, "")),
			id("attacks/sneak_kick"), JsonParser.parseString(file.formatted("Sneak Kick", "use", 5, sneaking))), helper.getLevel().registryAccess());
		ItemStack plain = new ItemStack(Items.BAMBOO), storm = plain.copy();
		CustomData.update(DataComponents.CUSTOM_DATA, storm, tag -> tag.putString("style", "storm"));
		helper.assertValueEqual(List.of(id("kick"), id("sneak_kick"), id("whip"), id("second"), id("third")),
			attacks.listed(plain).stream().map(Attack::id).toList(), "listed for a plain one");
		helper.assertValueEqual(List.of(id("kick"), id("sneak_kick"), id("eye")), attacks.listed(storm).stream().map(Attack::id).toList(), "listed for the styled one");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void heldAttacksNamesTheWeaponFile(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BAMBOO));
		List<String> output = new ArrayList<>();
		CommandSource capture = new CommandSource() {
			@Override
			public void sendSystemMessage(Component message) {
				output.add(message.getString());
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
		helper.getLevel().getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack().withSource(capture).withPermission(2),
			"ucm attacks held");
		helper.assertTrue(output.contains("minecraft:bamboo uses ucmgametest:weapons/listless"), "output: " + output);
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void aWeaponWithoutAttacksLeavesVanillaAttacks(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 3, 0, 1);
		player.attack(zombie);
		helper.assertValueEqual(zombie.getMaxHealth(), zombie.getHealth(), "health after an item with a click attack");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BONE));
		player.attack(zombie);
		helper.assertTrue(zombie.getHealth() < zombie.getMaxHealth(), "the vanilla attack didn't hurt");
		zombie.discard();
		steps(helper, player, Map.of(1, () -> {}));
	}

	@GameTest(template = "empty")
	public static void aFailedConditionCanLeaveTheVanillaAttack(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 3, 0, 1);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_HOE));
		player.attack(zombie);
		helper.assertValueEqual(zombie.getMaxHealth(), zombie.getHealth(), "health with the option off");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_SWORD));
		player.setSprinting(true);
		player.attack(zombie);
		helper.assertValueEqual(zombie.getMaxHealth(), zombie.getHealth(), "health while the attack can start");
		request(player, "vanilla", 1);
		helper.assertValueEqual("[attack.poke 1]", playing(player), "playing");
		player.setSprinting(false);
		player.attack(zombie);
		helper.assertValueEqual(zombie.getMaxHealth(), zombie.getHealth(), "health during the attack");
		PlayerAttacks.stop(player);
		player.attack(zombie);
		helper.assertTrue(zombie.getHealth() < zombie.getMaxHealth(), "the vanilla attack didn't hurt during the cooldown");
		zombie.discard();

		// an attack only starts once per tick
		steps(helper, player, Map.of(1, () -> {
			Zombie other = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 3, 0, 1);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_SHOVEL));
			request(player, "vanilla_cooling", 2);
			helper.assertValueEqual("[attack.poke 2]", playing(player), "playing");
			PlayerAttacks.stop(player);
			player.attack(other);
			helper.assertValueEqual(other.getMaxHealth(), other.getHealth(), "health while an attack that could start cools down");
			other.discard();
		}));
	}

	@GameTest(template = "empty")
	public static void scriptsStartAndStopAttacks(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/start", """
			{"params": {"p": "player", "a": "string"}, "returns": "boolean", "value": {"type": "start_attack", "of": "$p", "attack": "$a"}}""",
				"functions/force", """
			{"params": {"p": "player", "a": "string"}, "returns": "boolean",
				"value": {"type": "start_attack", "of": "$p", "attack": "$a", "force": true}}""", "functions/stop", """
			{"params": {"p": "player"}, "body": [{"type": "stop_attack", "of": "$p"}]}""", "functions/playing", """
			{"params": {"p": "player", "a": "string"}, "returns": "boolean", "value": {"type": "attack_playing", "of": "$p", "attack": "$a"}}""",
				"functions/any", """
			{"params": {"p": "player"}, "returns": "boolean", "value": {"type": "attack_playing", "of": "$p"}}""");
		helper.assertTrue(scripts.errors().isEmpty(), "blocks didn't compile: " + scripts.errors());
		ServerPlayer player = player(helper);
		helper.assertValueEqual(true, scripts.function(id("start")).invoke(new Ctx(0, 100_000), player, "ucmgametest:scripted"), "start_attack");
		helper.assertValueEqual("[attack.poke -1]", playing(player), "one start");
		helper.assertValueEqual(true, scripts.function(id("playing")).invoke(new Ctx(0, 100_000), player, "ucmgametest:scripted"), "its own id");
		helper.assertValueEqual(false, scripts.function(id("playing")).invoke(new Ctx(0, 100_000), player, "ucmgametest:slash_1"), "another id");
		scripts.function(id("stop")).invoke(new Ctx(0, 100_000), player);
		helper.assertValueEqual("[]", playing(player), "playing after stop_attack");
		helper.assertValueEqual(false, scripts.function(id("any")).invoke(new Ctx(0, 100_000), player), "attack_playing after stop_attack");
		helper.assertValueEqual(List.of(-1), refused(player), "client told to stop");

		helper.assertValueEqual(false, scripts.function(id("start")).invoke(new Ctx(0, 100_000), player, "ucmgametest:slash_2"), "no window open");
		helper.assertValueEqual(true, scripts.function(id("force")).invoke(new Ctx(0, 100_000), player, "ucmgametest:slash_2"), "force");
		helper.assertValueEqual("[attack.poke -2]", playing(player), "playing slash_2");
		helper.assertValueEqual(List.of(new AttackPlayPayload(id("scripted"), -1), new AttackPlayPayload(id("slash_2"), -2)), started(player),
			"client told to start");
		PlayerAttacks.forget(player);
		Animator.forget(player);
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	// what the server does once a player closes the credits
	@GameTest(template = "empty")
	public static void theEndDropsTheAttack(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		request(player, "slash_1", 1);
		helper.assertTrue(PlayerAttacks.playing(player, id("slash_1")), "slash_1 didn't start");
		ServerPlayer back = helper.getLevel().getServer().getPlayerList().respawn(player, true, Entity.RemovalReason.CHANGED_DIMENSION);
		player.connection.player = back;
		helper.assertValueEqual(player.getId(), back.getId(), "id of the new player");
		boolean left = PlayerAttacks.playing(back, null);
		helper.getLevel().getServer().getPlayerList().remove(back);
		helper.assertFalse(left, "the new player still has the old one's attack");
		helper.succeed();
	}

	@GameTest(template = "empty", timeoutTicks = 120)
	public static void attacksChainInTheirWindow(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		request(player, "slash_1", 1);
		steps(helper, player, Map.of(5, () -> {
			request(player, "slash_2", 2);
			helper.assertValueEqual(List.of(2, 1), refused(player), "refused before the window");
			helper.assertFalse(PlayerAttacks.playing(player, null), "slash_1 still runs, its client already stopped it");
			helper.assertValueEqual("[]", playing(player), "playing after the refusal");
			request(player, "slash_1", 3);
			request(player, "slash_2", 2);
			helper.assertValueEqual(List.of(2, 1, 2), refused(player), "refused an old number");
			helper.assertValueEqual("[attack.slash 3]", playing(player), "an old number stops nothing");
		}, 17, () -> {
			helper.assertTrue(PlayerAttacks.open(player, null), "no combo window 12 ticks into slash_1");
			request(player, "slash_1", 4);
			helper.assertValueEqual("[attack.slash 4]", playing(player), "slash_1 again inside the window");
		}, 29, () -> {
			request(player, "slash_2", 5);
			helper.assertValueEqual("[attack.poke 5]", playing(player), "slash_2 inside the window");
		}, 40, () -> request(player, "slash_1", 6), 65, () -> {
			helper.assertValueEqual("[]", playing(player), "slash_1 is over");
			request(player, "slash_2", 7);
			helper.assertValueEqual("[attack.poke 7]", playing(player), "slash_2 while the window lingers");
		}, 70, () -> request(player, "slash_1", 8), 104, () -> {
			request(player, "slash_2", 9);
			helper.assertValueEqual(List.of(2, 1, 2, 9), refused(player), "refused after the linger");
		}));
	}

	@GameTest(template = "empty")
	public static void theNextOneCanComeATickEarly(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		request(player, "poke", 1);
		steps(helper, player, Map.of(3, () -> {
			helper.assertValueEqual("[attack.poke 1]", playing(player), "a tick before its end");
			request(player, "slash_1", 2);
			helper.assertValueEqual("[attack.slash 2]", playing(player), "slash_1 right after poke");
			helper.assertValueEqual(List.of(), refused(player), "refused");
		}));
	}

	// a reload reaches every other test too, so this runs in the editor batch
	@GameTest(template = "empty", batch = "ucm_editor")
	public static void aReloadEndsAttacks(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		request(player, "slash_1", 1);
		helper.assertValueEqual("[attack.slash 1]", playing(player), "playing before the reload");
		ScriptReloadListener.reload(helper.getLevel().getServer());
		helper.assertFalse(PlayerAttacks.playing(player, null), "slash_1 outlived the reload");
		helper.assertValueEqual("[]", playing(player), "playing after the reload");
		helper.assertValueEqual(List.of(1), refused(player), "client told to stop");
		steps(helper, player, Map.of(1, () -> {}));
	}

	@GameTest(template = "empty")
	public static void aBrokenAnimationStopsTheClientToo(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		request(player, "broken", 1);
		helper.assertValueEqual(List.of(1), refused(player), "client told to stop");
		steps(helper, player, Map.of(1, () -> helper.assertValueEqual("[]", playing(player), "playing")));
	}

	@GameTest(template = "empty")
	public static void aClientStartsOneAttackPerTick(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		request(player, "quick", 1);
		request(player, "quick", 2);
		helper.assertValueEqual(1.0, GoalTests.count(player, "attack_starts"), "starts in one tick");
		steps(helper, player, Map.of(1, () -> {
			helper.assertValueEqual(2.0, GoalTests.count(player, "attack_starts"), "starts a tick later");
			helper.assertValueEqual(List.of(), refused(player), "refused");
		}));
	}

	@GameTest(template = "empty")
	public static void cooldownStartsAtTheEnd(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		request(player, "poke", 1);
		steps(helper, player, Map.of(3, () -> {
			request(player, "poke", 2);
			helper.assertValueEqual(List.of(2, 1), refused(player), "refused right before its end");
		}, 4, () -> {
			request(player, "poke", 3);
			helper.assertValueEqual(List.of(2, 1, 3), refused(player), "refused right after its end");
		}, 24, () -> {
			request(player, "poke", 4);
			helper.assertValueEqual("[attack.poke 4]", playing(player), "poke after the cooldown");
		}));
	}

	@GameTest(template = "empty")
	public static void cooldownsSurviveARejoin(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		request(player, "poke", 1);
		steps(helper, player, Map.of(1, () -> {
			PlayerAttacks.forget(player);
			Animator.forget(player);
			request(player, "poke", 1);
			helper.assertValueEqual(List.of(1), refused(player), "refused after leaving mid attack");
		}, 2, () -> {
			PlayerAttacks.forget(player);
			request(player, "poke", 2);
			helper.assertValueEqual(List.of(1, 2), refused(player), "refused after leaving again");
		}, 24, () -> {
			request(player, "poke", 3);
			helper.assertValueEqual("[attack.poke 3]", playing(player), "poke after the cooldown");
		}));
	}

	@GameTest(template = "empty")
	public static void aLongHoldNeedsAPress(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT));
		charge(player, "charge_hold", 1);
		steps(helper, player, Map.of(4, () -> {
			helper.assertValueEqual(List.of(1), refused(player), "refused with no press");
			PlayerAttacks.hold(player, true, Util.getMillis());
			charge(player, "charge_hold", 2);
		}, 8, () -> {
			helper.assertValueEqual(List.of(1, 2), refused(player), "refused right after the press");
			PlayerAttacks.hold(player, true, Util.getMillis() - 2000);
			charge(player, "charge_hold", 3);
			helper.assertValueEqual("[attack.poke 3]", playing(player), "playing after two seconds");
		}, 14, () -> {
			charge(player, "charge_hold", 4);
		}, 18, () -> {
			helper.assertValueEqual(List.of(1, 2, 4), refused(player), "refused the second time in one press");
			PlayerAttacks.hold(player, false, Util.getMillis());
			// a short click before the kept release starts
			PlayerAttacks.hold(player, true, Util.getMillis());
			PlayerAttacks.hold(player, false, Util.getMillis());
			charge(player, "charge_release", 5);
			helper.assertValueEqual("[attack.poke 5]", playing(player), "playing after the release");
		}, 24, () -> {
			charge(player, "charge_release", 6);
		}, 28, () -> {
			helper.assertValueEqual(List.of(1, 2, 4, 6), refused(player), "refused with the release used up");
		}));
	}

	@GameTest(template = "empty")
	public static void anEarlyHoldWaitsForTheServer(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT));
		steps(helper, player, Map.of(4, () -> {
			// 37 of the 40 ticks
			PlayerAttacks.hold(player, true, Util.getMillis() - 1700);
			charge(player, "charge_hold", 1);
			helper.assertValueEqual("[]", playing(player), "playing too early");
			// test ticks don't run in real time
			Uninterruptibles.sleepUninterruptibly(200, TimeUnit.MILLISECONDS);
		}, 5, () -> {
			helper.assertValueEqual("[attack.poke 1]", playing(player), "playing on the retry");
			helper.assertValueEqual(List.of(), refused(player), "refused");
		}));
	}

	@GameTest(template = "empty")
	public static void theStartReadsTheHoldTheServerMeasured(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.PRISMARINE_SHARD));
		steps(helper, player, Map.of(1, () -> {
			press(player, 2000);
			PlayerAttacks.request(player, id("charge_up"), 1, 200, 0);
			// the tick of the press and two of slack on top
			helper.assertValueEqual(43.0, GoalTests.count(player, "charge_held"), "held after two seconds");
		}, 9, () -> {
			press(player, 500);
			PlayerAttacks.request(player, id("charge_up"), 2, 200, 0);
			helper.assertValueEqual(13.0, GoalTests.count(player, "charge_held"), "held after a short press that claims 200");
		}, 17, () -> {
			helper.assertTrue(PlayerAttacks.play(player, Scripts.current().attacks().attack(id("charge_up")), false), "a script couldn't start it");
			helper.assertValueEqual(0.0, GoalTests.count(player, "charge_held"), "held when a script starts it");
		}));
	}

	private static void press(ServerPlayer player, int millis) {
		long now = Util.getMillis();
		PlayerAttacks.hold(player, true, now - millis);
		PlayerAttacks.hold(player, false, now);
	}

	// charge_up shows its charge after 10 ticks
	@GameTest(template = "empty")
	public static void aHeldButtonShowsTheCharge(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.PRISMARINE_SHARD));
		String charging = "[attack.charge " + Playing.CHARGING + "]";
		PlayerAttacks.hold(player, true, Util.getMillis());
		steps(helper, player, Map.ofEntries(Map.entry(1, () -> {
			helper.assertValueEqual("[]", playing(player), "playing before the delay");
			PlayerAttacks.hold(player, true, Util.getMillis() - 2000);
		}), Map.entry(2, () -> {
			helper.assertValueEqual(charging, playing(player), "playing after two seconds");
			helper.assertTrue(held(player) >= 41, "started with too little held: " + held(player));
			float before = held(player);
			helper.runAfterDelay(3, () -> helper.assertValueEqual(before + 3, held(player), "held three ticks later"));
		}), Map.entry(6, () -> {
			PlayerAttacks.hold(player, false, Util.getMillis());
			helper.assertValueEqual("[]", playing(player), "playing after letting go");
			PlayerAttacks.hold(player, true, Util.getMillis() - 2000);
		}), Map.entry(7, () -> {
			helper.assertValueEqual(charging, playing(player), "playing in the next press");
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
		}), Map.entry(8, () -> {
			helper.assertValueEqual("[]", playing(player), "playing with a stick");
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.PRISMARINE_SHARD));
		}), Map.entry(9, () -> {
			helper.assertValueEqual(charging, playing(player), "playing with the item back");
			PlayerAttacks.play(player, Scripts.current().attacks().attack(id("charge_up")), false);
			helper.assertValueEqual("[attack.poke -1]", playing(player), "playing once the attack started");
		}), Map.entry(10, () -> {
			helper.assertValueEqual("[attack.poke -1]", playing(player), "playing a tick into the attack");
			PlayerAttacks.stop(player);
			PlayerAttacks.hold(player, false, Util.getMillis());
			PlayerAttacks.hold(player, true, Util.getMillis() - 2000);
		}), Map.entry(11, () -> {
			helper.assertValueEqual(charging, playing(player), "playing before the hold attack");
			PlayerAttacks.request(player, id("charge_press"), 1, 72000, 1);
			helper.assertValueEqual("[attack.poke 1]", playing(player), "playing once the hold attack started");
		}), Map.entry(12, () -> PlayerAttacks.stop(player)), Map.entry(13, () -> {
			helper.assertValueEqual("[]", playing(player), "playing after the hold attack while still held");
			PlayerAttacks.hold(player, false, Util.getMillis());
			PlayerAttacks.hold(player, true, Util.getMillis() - 2000);
		}), Map.entry(14, () -> {
			// the script attack this one didn't see gets it refused
			PlayerAttacks.request(player, id("charge_press"), 2, 72000, 0);
		}), Map.entry(15, () -> helper.assertValueEqual("[]", playing(player), "playing after the refused hold attack"))));
	}

	private static float held(ServerPlayer player) {
		return Animator.active(player).getFirst().values(player.level().getGameTime()).get("held");
	}

	private static void charge(ServerPlayer player, String attack, int sequence) {
		PlayerAttacks.request(player, id(attack), sequence, 72000, 0);
	}

	@GameTest(template = "empty")
	public static void itemStunAndDeathStopAnAttack(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		request(player, "slash_1", 1);
		steps(helper, player, Map.of(1, () -> {
			helper.assertValueEqual("[attack.slash 1]", playing(player), "slash_1 runs");
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
		}, 2, () -> {
			helper.assertValueEqual("[]", playing(player), "playing with a stick");
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BLAZE_ROD));
			request(player, "slash_1", 2);
			Hits.stun(player, 1);
			helper.assertValueEqual("[]", playing(player), "playing while stunned");
		}, 4, () -> {
			request(player, "slash_1", 3);
			helper.assertValueEqual("[attack.slash 3]", playing(player), "slash_1 after the stun");
			helper.assertValueEqual(3.0, GoalTests.count(player, "attack_starts"), "started every time");
			player.setHealth(0);
		}, 5, () -> helper.assertValueEqual("[]", playing(player), "playing while dead")));
	}

	@GameTest(template = "empty")
	public static void aHitAttackNeedsALandedHit(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREEZE_ROD));
		player.moveTo(helper.absoluteVec(new Vec3(3.5, 0, 0.5)), 0, 0);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 3, 0, 1);
		request(player, "swing", 1);
		steps(helper, player, Map.of(1, () -> {
			request(player, "swing_hit", 2);
			helper.assertValueEqual(List.of(2, 1), refused(player), "refused before a hit");
			request(player, "swing", 3);
		}, 3, () -> {
			Animator.hit(player, id("attack.swing"), 3, 0, List.of(pig.getId()), Strike.NONE);
			helper.assertTrue(pig.getHealth() < pig.getMaxHealth(), "the swing didn't hit");
			helper.assertValueEqual(List.of(3), landed(player), "client told about the hit");
			request(player, "swing_hit", 4);
			helper.assertValueEqual("[attack.poke 4]", playing(player), "playing swing_hit after the hit");
		}, 9, () -> request(player, "swing", 5), 10, () -> {
			request(player, "swing_hit", 6);
			helper.assertValueEqual(List.of(2, 1, 6, 5), refused(player), "refused on a new run that hit nothing");
			Animator.play(player, Scripts.current().animation(id("attack.swing")), 1, 0, 0, Double.POSITIVE_INFINITY, null, false, Map.of());
		}, 15, () -> {
			float health = pig.getHealth();
			Animator.hit(player, id("attack.swing"), Animator.active(player).getFirst().number(), 0, List.of(pig.getId()), Strike.NONE);
			helper.assertTrue(pig.getHealth() < health, "the plain animation didn't hit");
			helper.assertValueEqual(List.of(3), landed(player), "client told about a hit without an attack");
		}));
	}

	// stab hits for its whole 20 ticks but its window closes after 6
	@GameTest(template = "empty")
	public static void aWindowThatClosedAfterTheHitStillCounts(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREEZE_ROD));
		player.moveTo(helper.absoluteVec(new Vec3(3.5, 0, 0.5)), 0, 0);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 3, 0, 1);
		request(player, "stab", 1);
		steps(helper, player, Map.of(5, () -> Animator.hit(player, id("attack.stab"), 1, 0, List.of(pig.getId()), Strike.NONE), 14, () -> {
			helper.assertValueEqual(List.of(1), landed(player), "client told about the hit in the window");
			request(player, "stab_hit", 2);
			helper.assertValueEqual("[attack.poke 2]", playing(player), "playing stab_hit after the window closed");
		}, 20, () -> request(player, "stab", 3), 32, () -> {
			Animator.hit(player, id("attack.stab"), 3, 0, List.of(pig.getId()), Strike.NONE);
			helper.assertValueEqual(List.of(1, 3), landed(player), "client told about the late hit");
			request(player, "stab_hit", 4);
			helper.assertValueEqual(List.of(4, 3), refused(player), "refused with a hit after the window");
		}, 40, () -> request(player, "stab", 5), 45, () -> Animator.hit(player, id("attack.stab"), 5, 0, List.of(pig.getId()), Strike.NONE), 67, () -> {
			helper.assertValueEqual(List.of(1, 3, 5), landed(player), "client told about the last hit");
			request(player, "stab_hit", 6);
			helper.assertValueEqual(List.of(4, 3, 6), refused(player), "refused more than 20 ticks after the hit");
		}));
	}

	@GameTest(template = "empty")
	public static void aScriptStartIsToldBeforeItsHit(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/start", """
			{"params": {"p": "player", "a": "string"}, "returns": "boolean", "value": {"type": "start_attack", "of": "$p", "attack": "$a"}}""");
		helper.assertTrue(scripts.errors().isEmpty(), "start_attack didn't compile: " + scripts.errors());
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREEZE_ROD));
		player.moveTo(helper.absoluteVec(new Vec3(3.5, 0, 0.5)), 0, 0);
		helper.spawnWithNoFreeWill(EntityType.PIG, 3, 0, 1);
		steps(helper, player, Map.of(2, () -> {
			helper.assertValueEqual(true, scripts.function(id("start")).invoke(new Ctx(0, 100_000), player, "ucmgametest:burst"), "start_attack");
			EmbeddedChannel channel = (EmbeddedChannel) player.connection.getConnection().channel();
			channel.flushOutbound();
			List<String> told = new ArrayList<>();
			for (Object message : channel.outboundMessages()) {
				if (!(message instanceof ClientboundCustomPayloadPacket packet)) continue;
				if (packet.payload() instanceof AttackPlayPayload play) told.add("play " + play.sequence());
				if (packet.payload() instanceof AttackLandedPayload hit) told.add("landed " + hit.sequence());
			}
			helper.assertValueEqual(List.of("play -1", "landed -1"), told, "what the client heard");
		}));
	}

	// reach computes its range after the client already knows the play number
	@GameTest(template = "empty")
	public static void anAttackGetsItsResults(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		steps(helper, player, Map.of(2, () -> {
			helper.assertTrue(PlayerAttacks.play(player, Scripts.current().attacks().attack(id("reach")), false), "reach didn't start");
			EmbeddedChannel channel = (EmbeddedChannel) player.connection.getConnection().channel();
			channel.flushOutbound();
			List<String> told = new ArrayList<>();
			for (Object message : channel.outboundMessages()) {
				if (!(message instanceof ClientboundCustomPayloadPacket packet)) continue;
				if (packet.payload() instanceof AttackPlayPayload play) told.add("play " + play.sequence());
				if (packet.payload() instanceof AttackValuesPayload own)
					told.add(own.animation().getPath() + " " + own.sequence() + " " + own.results() + " " + own.values());
			}
			helper.assertValueEqual(List.of("play -1", "values.reach -1 [4.0] {reach=3.0}"), told, "what the client heard");
		}));
	}

	// guard's second stops row is ticks 8 to 12 which the server doesn't check, its cooldown is 20
	@GameTest(template = "empty")
	public static void aStopsRowEndsTheAttack(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREEZE_ROD));
		request(player, "guard", 1);
		steps(helper, player, Map.of(3, () -> {
			PlayerAttacks.stopRow(player, id("attack.guard"), 1, 2);
			PlayerAttacks.stopRow(player, id("attack.guard"), 2, 1);
			PlayerAttacks.stopRow(player, id("attack.heavy"), 1, 0);
		}, 4, () -> {
			helper.assertTrue(PlayerAttacks.playing(player, id("guard")), "a wrong row, play or animation stopped it");
			PlayerAttacks.stopRow(player, id("attack.guard"), 1, 1);
			helper.assertValueEqual("[]", playing(player), "playing after the request");
			helper.assertFalse(PlayerAttacks.playing(player, null), "guard still runs");
		}, 12, () -> {
			helper.assertValueEqual(List.of(), refused(player), "client told to stop");
			request(player, "guard", 2);
			helper.assertValueEqual(List.of(2), refused(player), "refused in its cooldown");
			request(player, "heavy", 3);
		}, 14, () -> {
			PlayerAttacks.stopRow(player, id("attack.heavy"), 3, 0);
			request(player, "heavy", 4);
			helper.assertValueEqual("[attack.heavy 4]", playing(player), "playing heavy again");
			helper.assertValueEqual(List.of(2), refused(player), "refused right after a stop");
		}));
	}

	@GameTest(template = "empty")
	public static void aStopDropsAWaitingStart(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREEZE_ROD));
		request(player, "brace", 1);
		PlayerAttacks.stopRow(player, id("attack.guard"), 1, 0);
		player.setSprinting(true);
		steps(helper, player, Map.of(1, () -> {
			helper.assertValueEqual("[]", playing(player), "playing after the stop");
		}, 6, () -> {
			helper.assertValueEqual("[]", playing(player), "playing once the wait was over");
			helper.assertValueEqual(List.of(), refused(player), "client told to stop");
			player.setSprinting(false);
			request(player, "brace", 2);
			PlayerAttacks.stopRow(player, id("attack.guard"), 2, 2);
			PlayerAttacks.stopRow(player, id("attack.guard"), 1, 0);
			player.setSprinting(true);
		}, 7, () -> {
			helper.assertValueEqual("[attack.guard 2]", playing(player), "playing after a stop for a wrong row and play");
		}));
	}

	// heavy's skips row goes to 0.3 seconds, its windup window is 0.2 to 0.4
	@GameTest(template = "empty")
	public static void anAttackGoesOnAfterASkip(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREEZE_ROD));
		request(player, "heavy", 1);
		steps(helper, player, Map.of(2, () -> {
			helper.assertFalse(PlayerAttacks.winding(player), "winding up before the window");
			Animator.skipRow(player, id("attack.heavy"), 1, 0);
			helper.assertTrue(PlayerAttacks.winding(player), "the windup window goes by the time before the skip");
		}, 4, () -> {
			helper.assertTrue(PlayerAttacks.playing(player, id("heavy")), "the skip ended the attack");
		}, 18, () -> {
			helper.assertFalse(PlayerAttacks.playing(player, null), "heavy didn't end earlier");
			helper.assertValueEqual(List.of(), refused(player), "client told to stop");
		}));
	}

	@GameTest(template = "empty")
	public static void aLandAttackWaitsForTheGround(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREEZE_ROD));
		player.moveTo(helper.absoluteVec(new Vec3(3.5, 20, 3.5)), 0, 0);
		player.setOnGround(true);
		request(player, "swing", 1);
		steps(helper, player, Map.of(1, () -> {
			request(player, "swing_land", 2);
			helper.assertValueEqual("[attack.poke 2]", playing(player), "playing swing_land on the ground");
			player.setOnGround(false);
		}, 7, () -> request(player, "swing", 3), 8, () -> {
			request(player, "swing_land", 4);
			helper.assertValueEqual("[attack.swing 3]", playing(player), "playing in the air");
			player.setOnGround(true);
		}, 9, () -> {
			helper.assertValueEqual("[attack.poke 4]", playing(player), "playing once the ground came");
			player.setOnGround(false);
		}, 15, () -> request(player, "swing", 5), 16, () -> request(player, "swing_land", 6), 17, () -> {
			helper.assertValueEqual(List.of(), refused(player), "refused before the wait was over");
		}, 18, () -> {
			helper.assertValueEqual(List.of(6, 5), refused(player), "refused after the wait");
			helper.assertValueEqual("[]", playing(player), "playing after the refusal");
		}));
	}

	// heavy winds up from tick 4 to 8, spawn protection runs out at 60 ticks
	@GameTest(template = "empty", timeoutTicks = 120)
	public static void aWindupWindowCanBeInterrupted(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/winding", """
			{"params": {"e": "living"}, "returns": "boolean", "value": {"type": "winding_up", "of": "$e"}}""", "functions/interrupt", """
			{"params": {"a": "living", "t": "living"}, "body": [{"type": "attack", "attacker": "$a", "target": "$t", "damage": 0.1,
				"ignore_iframes": true, "interrupt": true}]}""");
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		ServerPlayer player = player(helper);
		player.setGameMode(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREEZE_ROD));
		player.moveTo(helper.absoluteVec(new Vec3(2.5, 0, 1.5)), 0, 0);
		Husk husk = helper.spawnWithNoFreeWill(EntityType.HUSK, 2, 0, 3);
		steps(helper, player, Map.of(65, () -> request(player, "heavy", 1), 67, () -> {
			helper.assertValueEqual(false, winding(scripts, player), "winding_up before the window");
		}, 71, () -> {
			helper.assertValueEqual(true, winding(scripts, player), "winding_up in the window");
			scripts.function(id("interrupt")).invoke(new Ctx(0, 100_000), husk, player);
			helper.assertFalse(PlayerAttacks.playing(player, null), "heavy went on after the interrupt");
			helper.assertValueEqual(false, winding(scripts, player), "winding_up after the interrupt");
			helper.assertTrue(Hits.stunned(player), "no stun, so the client heard nothing");
		}, 75, () -> request(player, "heavy", 2), 85, () -> {
			helper.assertValueEqual(false, winding(scripts, player), "winding_up after the window");
			scripts.function(id("interrupt")).invoke(new Ctx(0, 100_000), husk, player);
			helper.assertTrue(PlayerAttacks.playing(player, id("heavy")), "an interrupt outside the window ended heavy");
			PlayerAttacks.stop(player);
			request(player, "swing", 3);
		}, 91, () -> {
			helper.assertTrue(PlayerAttacks.playing(player, id("swing")), "swing isn't running");
			helper.assertValueEqual(false, winding(scripts, player), "winding_up without a windup window");
		}));
	}

	private static Object winding(Scripts scripts, ServerPlayer player) {
		return scripts.function(id("winding")).invoke(new Ctx(0, 100_000), player);
	}
}
