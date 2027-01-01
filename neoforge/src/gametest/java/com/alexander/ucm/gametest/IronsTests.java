package com.alexander.ucm.gametest;

import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.attack.AttackBlockers;
import com.alexander.ucm.attack.PlayerAttacks;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.event.EventIndex;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.move.Stunnable;
import com.alexander.ucm.script.Frame;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.ChannelAttributes;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

// only runs with -Pirons or -Pirons=3, no Iron's imports so the other runs can load it
@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class IronsTests {
	private static final String LONG = "irons_spellbooks:greater_heal";
	private static final String INSTANT = "irons_spellbooks:heal";
	private static final String CONTINUOUS = "irons_spellbooks:cloud_of_regeneration";
	private static final String GUN = "irons_artifice:six_shooter";

	@GameTest(templateNamespace = "ucmirons", template = "empty", batch = "irons_mob", timeoutTicks = 100)
	public static void mobCastsAndStops(GameTestHelper helper) {
		Runnable restore = install(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		ping(zombie, "continuous");
		// 3.16 has no way to make a plain mob cast
		if (!ModList.get().isLoaded("skillcasting")) {
			helper.assertFalse(zombie.getTags().contains("ran"), "a plain mob can't cast here");
			restore.run();
			helper.succeed();
			return;
		}
		helper.assertTrue(zombie.getTags().contains("ran"), "cast_spell stopped the script");
		helper.assertTrue(zombie.getTags().contains("start " + CONTINUOUS + " 2"), "spell_start " + zombie.getTags());
		helper.assertTrue(zombie.getTags().contains("timed"), "spell_start had no length");
		helper.runAfterDelay(30, () -> {
			ping(zombie, "check");
			helper.assertTrue(zombie.getTags().contains("casting " + CONTINUOUS), "is_casting " + zombie.getTags());
			helper.assertTrue(zombie.getTags().contains("cast " + CONTINUOUS + " 2"), "spell_cast " + zombie.getTags());
			ping(zombie, "stop");
			helper.assertTrue(zombie.getTags().contains("end " + CONTINUOUS + " false"), "spell_end " + zombie.getTags());
			zombie.removeTag("casting " + CONTINUOUS);
			ping(zombie, "check");
			helper.assertTrue(zombie.getTags().contains("idle "), "still casting " + zombie.getTags());
			restore.run();
			helper.succeed();
		});
	}

	@GameTest(templateNamespace = "ucmirons", template = "empty", batch = "irons_player", timeoutTicks = 200)
	public static void playerCastsAndCancels(GameTestHelper helper) {
		Runnable restore = install(helper);
		ServerPlayer player = player(helper);
		ping(player, "mana");
		helper.assertTrue(player.getTags().contains("mana"), "set_mana and mana " + player.getTags());
		player.setShiftKeyDown(true);
		ping(player, "long");
		helper.assertTrue(player.getTags().contains("ran"), "cast_spell stopped the script");
		ping(player, "check");
		helper.assertTrue(player.getTags().contains("idle "), "a canceled cast started " + player.getTags());
		player.setShiftKeyDown(false);
		ping(player, "long");
		ping(player, "check");
		helper.assertTrue(player.getTags().contains("casting " + LONG), "is_casting " + player.getTags());
		helper.runAfterDelay(130, () -> {
			helper.assertTrue(player.getTags().contains("cast " + LONG + " 1"), "spell_cast " + player.getTags());
			helper.assertTrue(player.getTags().contains("end " + LONG + " true"), "spell_end " + player.getTags());
			ping(player, "instant");
		});
		helper.runAfterDelay(140, () -> {
			helper.assertTrue(player.getTags().contains("start " + INSTANT + " 1"), "spell_start " + player.getTags());
			helper.assertTrue(player.getTags().contains("cast " + INSTANT + " 1"), "spell_cast " + player.getTags());
			helper.assertTrue(player.getTags().contains("end " + INSTANT + " true"), "spell_end " + player.getTags());
			ping(player, "chain");
		});
		helper.runAfterDelay(145, () -> {
			player.removeTag("casting " + LONG);
			ping(player, "check");
			helper.assertTrue(player.getTags().contains("casting " + LONG), "a cast from spell_cast " + player.getTags());
			ping(player, "stop");
			restore.run();
			done(helper, player);
		});
	}

	@GameTest(templateNamespace = "ucmirons", template = "empty", batch = "irons_attack", timeoutTicks = 100)
	public static void startedCastsStopAttacks(GameTestHelper helper) {
		Runnable restore = install(helper);
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREEZE_ROD));
		ping(player, "mana");
		helper.assertTrue(PlayerAttacks.play(player, Scripts.current().attacks().attack(id("heavy")), false), "attack didn't start");
		ping(player, "long");
		helper.assertTrue(PlayerAttacks.playing(player, null), "cast_spell stopped the attack");
		ping(player, "stop");
		command(helper, player, INSTANT);
		helper.assertTrue(PlayerAttacks.playing(player, null), "an instant spell stopped the attack");
		// it ends on the next tick, a new cast can't replace it before that
		helper.runAfterDelay(2, () -> {
			command(helper, player, LONG);
			helper.assertFalse(PlayerAttacks.playing(player, null), "the attack kept running through a cast");
			ping(player, "stop");
			restore.run();
			done(helper, player);
		});
	}

	@GameTest(templateNamespace = "ucmirons", template = "empty", batch = "irons_gun_mob", timeoutTicks = 600)
	public static void mobShootsAndReloads(GameTestHelper helper) {
		Runnable restore = installGuns(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		zombie.setXRot(-90);
		shootAndReload(helper, zombie).thenExecute(() -> {
			restore.run();
			helper.succeed();
		});
	}

	@GameTest(templateNamespace = "ucmirons", template = "empty", batch = "irons_gun_player", timeoutTicks = 600)
	public static void playerShootsAndReloads(GameTestHelper helper) {
		Runnable restore = installGuns(helper);
		ServerPlayer player = player(helper);
		player.setXRot(-90);
		helper.assertFalse(AttackBlockers.ownsButton(player), "a rod took the attack button");
		player.setItemInHand(InteractionHand.MAIN_HAND, gun());
		helper.assertTrue(AttackBlockers.ownsButton(player), "a gun left the attack button to attacks");
		shootAndReload(helper, player).thenExecute(() -> {
			restore.run();
			done(helper, player);
		});
	}

	private static GameTestSequence shootAndReload(GameTestHelper helper, LivingEntity entity) {
		entity.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
		ping(entity, "shoot");
		ping(entity, "reload");
		expect(helper, entity, "check", "ammo 0", "idle");
		ItemStack first = gun(), second = gun();
		entity.setItemInHand(InteractionHand.MAIN_HAND, first);
		expect(helper, entity, "check", "ammo 6", "idle");
		((Stunnable) entity).ucm$setStunnedUntil(entity.level().getGameTime() + 20);
		ping(entity, "shoot");
		expect(helper, entity, "check", "ammo 6");
		((Stunnable) entity).ucm$setStunnedUntil(0);
		ping(entity, "shoot");
		helper.assertTrue(entity.getTags().contains("shot " + GUN), "gun_shot " + entity.getTags());
		helper.assertTrue(Animator.playing(entity, id("gun_fire")), "a shot didn't move the body");
		expect(helper, entity, "check", "ammo 5");
		ping(entity, "reload");
		expect(helper, entity, "check", "reloading");
		return helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(entity.getTags().contains("end " + GUN + " true"), "a full reload " + entity.getTags()))
			.thenExecute(() -> {
				helper.assertTrue(entity.getTags().contains("reload " + GUN + " 1"), "gun_reload " + entity.getTags());
				helper.assertTrue(entity.getTags().contains("timed"), "gun_reload had no length");
				expect(helper, entity, "check", "ammo 6", "idle");
				ping(entity, "shoot");
			})
			.thenIdle(40)
			.thenExecute(() -> {
				ping(entity, "shoot");
				ping(entity, "reload");
			})
			.thenIdle(3)
			.thenExecute(() -> {
				entity.getTags().removeIf(tag -> tag.startsWith("reload ") || tag.startsWith("end "));
				helper.assertTrue(Animator.playing(entity, id("gun_reload")), "a reload didn't move the body");
				ping(entity, "look");
				helper.assertTrue(entity.getTags().contains("looked"), "the gun animation blocks stopped the script");
				entity.setItemInHand(InteractionHand.MAIN_HAND, second);
			})
			.thenIdle(3)
			.thenExecute(() -> {
				helper.assertFalse(Animator.playing(entity, id("gun_reload")), "the reload went on with the other gun");
				// mock players never notice what they hold
				if (entity instanceof Zombie) helper.assertTrue(Animator.playing(entity, id("gun_draw")), "drawing didn't move the body");
				helper.assertTrue(entity.getTags().contains("end " + GUN + " false"), "the gun was put away " + entity.getTags());
				helper.assertFalse(entity.getTags().stream().anyMatch(tag -> tag.startsWith("reload ")), "the other gun isn't reloading " + entity.getTags());
				entity.setItemInHand(InteractionHand.MAIN_HAND, first);
			})
			.thenIdle(3)
			.thenExecute(() -> helper.assertTrue(entity.getTags().stream().anyMatch(tag -> tag.startsWith("reload ")), "picked up again " + entity.getTags()))
			.thenWaitUntil(() -> helper.assertTrue(entity.getTags().contains("end " + GUN + " true"), "the second reload " + entity.getTags()));
	}

	private static ItemStack gun() {
		return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(GUN)));
	}

	private static void expect(GameTestHelper helper, LivingEntity entity, String note, String... tags) {
		entity.getTags().removeIf(tag -> tag.startsWith("ammo ") || tag.equals("idle") || tag.equals("reloading"));
		ping(entity, note);
		for (String tag : tags) helper.assertTrue(entity.getTags().contains(tag), tag + " " + entity.getTags());
	}

	private static Runnable installGuns(GameTestHelper helper) {
		String gun = "{\"type\": \"get\", \"property\": \"id\", \"of\": \"$gun\"}";
		String reloading = "{\"type\": \"is_reloading\", \"of\": \"$this\"}";
		return install(helper, List.of("gun_shot", "gun_reload", "gun_reload_end"),
			"events/ping", "{\"trigger\": \"ucmgametest:ping\", \"actions\": [" + String.join(", ",
				when("look", "{\"type\": \"play_gun_animation\", \"of\": \"$this\", \"animation\": \"ucmgametest:gun_draw\"}, {\"type\": \"stop_gun_animation\", \"of\": \"$this\"}, " + mark("looked")),
				when("shoot", "{\"type\": \"shoot_gun\", \"of\": \"$this\"}"),
				when("reload", "{\"type\": \"reload_gun\", \"of\": \"$this\"}"),
				when("check", mark("ammo ", "{\"type\": \"gun_ammo\", \"of\": \"$this\"}") + ", {\"type\": \"if\", \"condition\": " + reloading
					+ ", \"then\": [" + mark("reloading") + "], \"else\": [" + mark("idle") + "]}")) + "]}",
			"events/shot", "{\"trigger\": \"gun_shot\", \"actions\": [" + mark("shot ", gun) + "]}",
			"events/reload", "{\"trigger\": \"gun_reload\", \"actions\": [" + mark("reload ", gun, " ", "$rounds") + ", "
				+ "{\"type\": \"if\", \"condition\": {\"type\": \"greater\", \"a\": \"$length\", \"b\": 0}, \"then\": [" + mark("timed") + "]}]}",
			"events/reload_end", "{\"trigger\": \"gun_reload_end\", \"actions\": [" + mark("end ", gun, " ", "$finished") + "]}");
	}

	// Iron's own command, so the cast isn't from a script
	private static void command(GameTestHelper helper, ServerPlayer player, String spell) {
		String caster = ModList.get().isLoaded("skillcasting") ? "cast entity " : "cast ";
		var server = helper.getLevel().getServer();
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), caster + player.getStringUUID() + " " + spell + " 1");
	}

	// mock players never negotiate the other mods' channels either
	@SuppressWarnings("unchecked")
	static void listenToAll(ServerPlayer player) {
		try {
			var field = NetworkRegistry.class.getDeclaredField("PAYLOAD_REGISTRATIONS");
			field.setAccessible(true);
			var registrations = (Map<ConnectionProtocol, Map<ResourceLocation, ?>>) field.get(null);
			Set<ResourceLocation> ids = registrations.get(ConnectionProtocol.PLAY).keySet();
			ChannelAttributes.getOrCreateCommonChannels(player.connection.getConnection(), ConnectionProtocol.PLAY)
				.addAll(ids.stream().filter(id -> !id.getNamespace().equals("ucm")).toList());
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static ServerPlayer player(GameTestHelper helper) {
		ServerPlayer player = AttackFileTests.player(helper);
		player.moveTo(helper.absoluteVec(new Vec3(1.5, 1, 1.5)), 0, 0);
		return player;
	}

	private static void done(GameTestHelper helper, ServerPlayer player) {
		PlayerAttacks.forget(player);
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	private static void ping(LivingEntity entity, String note) {
		Frame frame = UCMGameTest.PING.frame(entity);
		frame.obj(UCMGameTest.PING_NOTE.slot(), note);
		UCMGameTest.PING.fire(entity, frame, 1000);
	}

	// blocks go in as they are, everything else as text
	private static String mark(String... parts) {
		String joined = Arrays.stream(parts).map(part -> part.startsWith("{") ? part : "\"" + part + "\"").collect(Collectors.joining(", "));
		return "{\"type\": \"ucmgametest:mark\", \"on\": \"$this\", \"tag\": {\"type\": \"concat\", \"parts\": [" + joined + "]}}";
	}

	private static String when(String note, String actions) {
		return "{\"type\": \"if\", \"condition\": {\"type\": \"equals\", \"a\": \"$note\", \"b\": \"" + note + "\"}, \"then\": [" + actions + "]}";
	}

	private static String cast(String spell, int level) {
		return "{\"type\": \"cast_spell\", \"of\": \"$this\", \"spell\": \"" + spell + "\", \"level\": " + level + "}, " + mark("ran");
	}

	private static Runnable install(GameTestHelper helper) {
		boolean spellbooks = ModList.get().isLoaded("irons_spellbooks");
		String mana = spellbooks ? "{\"type\": \"set_mana\", \"of\": {\"type\": \"as_player\", \"entity\": \"$this\"}, \"value\": 90}, {\"type\": \"if\", \"condition\": {\"type\": \"equals\", \"a\": "
			+ "{\"type\": \"mana\", \"of\": {\"type\": \"as_player\", \"entity\": \"$this\"}}, \"b\": 90}, \"then\": [" + mark("mana") + "]}, {\"type\": \"set_mana\", \"of\": {\"type\": \"as_player\", \"entity\": \"$this\"}, \"value\": 100}" : "";
		String casting = "{\"type\": \"casting_spell\", \"of\": \"$this\"}";
		return install(helper, List.of("spell_start", "spell_cast", "spell_end"),
			"events/ping", "{\"trigger\": \"ucmgametest:ping\", \"actions\": [" + String.join(", ",
				when("continuous", cast(CONTINUOUS, 2)), when("long", cast(LONG, 1)), when("instant", cast(INSTANT, 1)), when("chain", cast(INSTANT, 2)), when("mana", mana),
				when("stop", "{\"type\": \"stop_casting\", \"of\": \"$this\"}"),
				when("check", "{\"type\": \"if\", \"condition\": {\"type\": \"is_casting\", \"of\": \"$this\"}, \"then\": ["
					+ mark("casting ", casting) + "], \"else\": [" + mark("idle ", casting) + "]}")) + "]}",
			"events/start", "{\"trigger\": \"spell_start\", \"actions\": [" + mark("start ", "$spell", " ", "$spell_level") + ", "
				+ "{\"type\": \"if\", \"condition\": {\"type\": \"greater\", \"a\": \"$length\", \"b\": 0}, \"then\": [" + mark("timed") + "]}, "
				+ "{\"type\": \"if\", \"condition\": {\"type\": \"get\", \"property\": \"is_sneaking\", \"of\": \"$this\"}, \"then\": [{\"type\": \"cancel\"}]}]}",
			"events/cast", "{\"trigger\": \"spell_cast\", \"actions\": [" + mark("cast ", "$spell", " ", "$spell_level") + ", "
				+ "{\"type\": \"if\", \"condition\": {\"type\": \"equals\", \"a\": \"$spell_level\", \"b\": 2}, \"then\": [{\"type\": \"if\", \"condition\": {\"type\": \"equals\", \"a\": \"$spell\", \"b\": \"" + INSTANT + "\"}, \"then\": ["
				+ cast(LONG, 1) + "]}]}]}",
			"events/end", "{\"trigger\": \"spell_end\", \"actions\": [" + mark("end ", "$spell", " ", "$finished") + "]}");
	}

	private static Runnable install(GameTestHelper helper, List<String> names, String... files) {
		Scripts scripts = CombatTriggerTests.load(helper, files);
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		List<Trigger> triggers = new ArrayList<>(List.of(UCMGameTest.PING));
		names.forEach(name -> triggers.add(trigger(name)));
		Map<Trigger, EventIndex> before = new HashMap<>();
		for (Trigger trigger : triggers) {
			before.put(trigger, trigger.events());
			trigger.use(scripts.events(trigger));
		}
		return () -> before.forEach(Trigger::use);
	}

	private static Trigger trigger(String path) {
		return Triggers.REGISTRY.get(ResourceLocation.fromNamespaceAndPath("ucm", path));
	}
}
