package com.alexander.ucm.gametest;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.event.EventIndex;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.input.HeldKeys;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.store.DataKey;
import com.alexander.ucm.store.DataStore;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class DataTests {
	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	private static Object value(Entity entity, String key) {
		DataStore.Entry entry = PlatformHelper.getInstance().dataStore(entity).get(DataKey.active(id(key)));
		return entry == null ? null : entry.value();
	}

	@GameTest(template = "empty")
	public static void packKeys(GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		HeldKeys.set(player, id("dash"), true);
		helper.assertValueEqual(1.0, value(player, "dash_presses"), "runs of the key_pressed event");
		helper.assertValueEqual(true, dashHeld(player), "key_down while it's held");
		HeldKeys.set(player, id("nothing"), true);
		helper.assertFalse(HeldKeys.held(player, id("nothing")), "a key no file has got held");
		helper.assertValueEqual(1.0, value(player, "dash_presses"), "runs after an unknown key");
		HeldKeys.set(player, id("dash"), false);
		helper.assertValueEqual(false, dashHeld(player), "key_down after the release");
		for (int i = 0; i < 50; i++) {
			HeldKeys.set(player, id("dash"), true);
			HeldKeys.set(player, id("dash"), false);
		}
		helper.assertValueEqual(16.0, value(player, "dash_presses"), "presses taken in one tick");
		helper.assertValueEqual(false, dashHeld(player), "key_down after the last release");
		helper.succeed();
	}

	private static Object dashHeld(Player player) {
		return Scripts.current().function(id("dash_held")).invoke(new Ctx(0, 1000), player);
	}

	@GameTest(template = "empty")
	public static void entityRoundTrip(GameTestHelper helper) {
		DataKey mana = DataKey.active(id("mana"));
		helper.assertTrue(mana != null, "ucmgametest:mana isn't loaded");
		DataKey gone = Scripts.load(Map.<ResourceLocation, JsonElement>of(id("data/gone"), JsonParser.parseString("""
			{"type": "string"}""")), Side.SERVER, helper.getLevel().registryAccess()).key(id("gone"));

		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		DataStore store = PlatformHelper.getInstance().dataStore(zombie);
		store.set(mana, 12.5, 100);
		store.set(gone, "kept", -1);

		Zombie loaded = EntityType.ZOMBIE.create(helper.getLevel());
		loaded.load(zombie.saveWithoutId(new CompoundTag()));
		DataStore.Entry entry = PlatformHelper.getInstance().dataStore(loaded).get(mana);
		helper.assertTrue(entry != null, "mana entry was lost in the round trip");
		helper.assertValueEqual(12.5, entry.value(), "mana value");
		helper.assertValueEqual(100, entry.ticks(), "mana ticks left");

		Zombie again = EntityType.ZOMBIE.create(helper.getLevel());
		again.load(loaded.saveWithoutId(new CompoundTag()));
		DataStore.Entry kept = PlatformHelper.getInstance().dataStore(again).get(gone);
		helper.assertTrue(kept != null, "entry for an unloaded key was lost in the round trip");
		helper.assertValueEqual("kept", kept.value(), "unloaded key value");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void mapData(GameTestHelper helper) {
		Scripts scripts = Scripts.load(Map.<ResourceLocation, JsonElement>of(id("data/threat"), JsonParser.parseString("""
			{"type": "map<number>", "default": {"zed": 1, "amy": 2, "bob": 3}}""")), Side.SERVER, helper.getLevel().registryAccess());
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		DataKey threat = scripts.key(id("threat"));
		helper.assertValueEqual("{zed=1.0, amy=2.0, bob=3.0}", threat.fallback().toString(), "default");

		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		PlatformHelper.getInstance().dataStore(zombie).set(threat, threat.fallback(), -1);
		Zombie loaded = EntityType.ZOMBIE.create(helper.getLevel());
		loaded.load(zombie.saveWithoutId(new CompoundTag()));
		DataStore.Entry entry = PlatformHelper.getInstance().dataStore(loaded).get(threat);
		helper.assertTrue(entry != null, "the map was lost in the round trip");
		helper.assertValueEqual("{zed=1.0, amy=2.0, bob=3.0}", entry.value().toString(), "loaded map");

		for (String wrong : List.of("[]", "{\"zed\": \"a\"}")) {
			Scripts bad = Scripts.load(Map.<ResourceLocation, JsonElement>of(id("data/bad"), JsonParser.parseString("""
				{"type": "map<number>", "default": %s}""".formatted(wrong))), Side.SERVER, helper.getLevel().registryAccess());
			helper.assertTrue(bad.errors().toString().contains("expected a map<number> value"), wrong + " loaded: " + bad.errors());
		}
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void worldData(GameTestHelper helper) {
		Scripts scripts = Scripts.load(Map.<ResourceLocation, JsonElement>of(
			id("data/world_count"), JsonParser.parseString("""
				{"type": "number"}"""),
			id("events/count"), JsonParser.parseString("""
				{"trigger": "entity_tick", "entities": "minecraft:pig", "priority": 10, "actions": [
					{"type": "store", "key": "world_count", "of": {"type": "world"},
						"value": {"type": "add", "a": {"type": "data", "key": "world_count", "of": "$level"}, "b": 3}}
				]}"""),
			id("events/read"), JsonParser.parseString("""
				{"trigger": "entity_tick", "entities": "minecraft:pig", "actions": [
					{"type": "set", "property": "health", "of": "$this", "value": {"type": "data", "key": "world_count", "of": {"type": "world"}}}
				]}""")
		), Side.SERVER, helper.getLevel().registryAccess());
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		PlatformHelper.getInstance().dataStore(helper.getLevel().getServer().overworld()).remove(scripts.key(id("world_count")));

		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		EventIndex index = scripts.events(Triggers.ENTITY_TICK);
		index.fire(pig, 100_000);
		index.fire(pig, 100_000);
		helper.assertValueEqual(6.0f, pig.getHealth(), "pig health read from the world count");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void timedExpiry(GameTestHelper helper) {
		Scripts scripts = Scripts.load(Map.<ResourceLocation, JsonElement>of(
			id("data/timer"), JsonParser.parseString("""
				{"type": "number"}"""),
			id("events/start"), JsonParser.parseString("""
				{"trigger": "entity_tick", "actions": [{"type": "store", "key": "timer", "of": "$this", "value": 7, "duration": 1}]}""")
		), Side.SERVER, helper.getLevel().registryAccess());
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		scripts.events(Triggers.ENTITY_TICK).fire(pig, 100_000);

		helper.runAfterDelay(19, () -> helper.assertValueEqual(7.0, value(pig, "timer"), "timer one tick before it runs out"));
		helper.runAfterDelay(20, () -> {
			helper.assertTrue(value(pig, "timer") == null, "timer is still there after 20 ticks");
			helper.assertValueEqual(true, value(pig, "was_expired"), "expired flag");
		});
		helper.runAfterDelay(30, () -> {
			helper.assertValueEqual(1.0, value(pig, "removed_count"), "data_removed runs");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void spawnOnce(GameTestHelper helper) {
		Chicken chicken = helper.spawnWithNoFreeWill(EntityType.CHICKEN, 1, 1, 1);
		helper.assertTrue(value(chicken, "spawn_count") == null, "entity_spawn ran in the join");
		helper.runAfterDelay(1, () -> {
			helper.assertValueEqual(1.0, value(chicken, "spawn_count"), "entity_spawn runs on the first tick");

			CompoundTag saved = chicken.saveWithoutId(new CompoundTag());
			chicken.discard();
			Chicken loaded = EntityType.CHICKEN.create(helper.getLevel());
			loaded.load(saved);
			helper.getLevel().addFreshEntity(loaded);
			helper.runAfterDelay(2, () -> {
				helper.assertValueEqual(1.0, value(loaded, "spawn_count"), "entity_spawn runs for the same chicken loaded again");
				helper.succeed();
			});
		});
	}

	@GameTest(template = "empty")
	public static void conversionKeepsData(GameTestHelper helper) {
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		helper.runAfterDelay(1, () -> {
			PlatformHelper.getInstance().dataStore(pig).set(DataKey.active(id("mana")), 4.0, -1);
			pig.thunderHit(helper.getLevel(), EntityType.LIGHTNING_BOLT.create(helper.getLevel()));
			List<ZombifiedPiglin> piglins = helper.getEntities(EntityType.ZOMBIFIED_PIGLIN);
			helper.assertValueEqual(1, piglins.size(), "zombified piglins after the lightning");
			ZombifiedPiglin piglin = piglins.getFirst();
			helper.assertValueEqual(4.0, value(piglin, "mana"), "mana after the conversion");
			helper.assertFalse(PlatformHelper.getInstance().dataStore(piglin).markSpawned(), "converted mob counts as a new spawn");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void conversionBeforeTick(GameTestHelper helper) {
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		pig.thunderHit(helper.getLevel(), EntityType.LIGHTNING_BOLT.create(helper.getLevel()));
		ZombifiedPiglin piglin = helper.getEntities(EntityType.ZOMBIFIED_PIGLIN).getFirst();
		helper.assertFalse(PlatformHelper.getInstance().dataStore(piglin).markSpawned(), "mob converted before its first tick counts as a new spawn");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void reloadRemovedKey(GameTestHelper helper) {
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		DataStore store = PlatformHelper.getInstance().dataStore(pig);
		store.set(DataKey.active(id("timer")), 4.0, 5);

		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		SimpleJsonResourceReloadListener.scanDirectory(helper.getLevel().getServer().getResourceManager(), "ucm", new Gson(), files);
		files.remove(id("data/timer"));
		// reinstall the same instance, a fresh load has new weapons and cancels every running attack
		Scripts before = Scripts.current();
		Scripts.load(files, Side.SERVER, helper.getLevel().registryAccess()).install();
		try {
			for (int i = 0; i < 10; i++) store.tick();
		} finally {
			before.install();
		}

		DataStore.Entry entry = store.get(DataKey.active(id("timer")));
		helper.assertTrue(entry != null, "timer was dropped while its key was gone");
		helper.assertValueEqual(4.0, entry.value(), "timer value");
		helper.assertValueEqual(5, entry.ticks(), "timer ticks left");
		helper.assertTrue(value(pig, "removed_count") == null, "data_removed ran for a key that was gone");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void keepOnDeath(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		DataStore store = PlatformHelper.getInstance().dataStore(player);
		store.markSpawned();
		store.set(DataKey.active(id("kept")), 3.0, -1);
		store.set(DataKey.active(id("mana")), 5.0, 200);

		ServerPlayer respawned = respawn(helper, player, false);
		helper.assertValueEqual(3.0, value(respawned, "kept"), "keep_on_death entry after death");
		helper.assertTrue(value(respawned, "mana") == null, "plain entry survived death");
		helper.assertFalse(PlatformHelper.getInstance().dataStore(respawned).markSpawned(), "respawned player counts as a new spawn");

		ServerPlayer back = respawn(helper, player, true);
		helper.assertValueEqual(3.0, value(back, "kept"), "keep_on_death entry after leaving the end");
		helper.assertValueEqual(5.0, value(back, "mana"), "plain entry after leaving the end");
		helper.assertValueEqual(200, PlatformHelper.getInstance().dataStore(back).get(DataKey.active(id("mana"))).ticks(),
			"ticks left after leaving the end");
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	// what PlayerList.respawn does to the old player, without moving anyone
	private static ServerPlayer respawn(GameTestHelper helper, ServerPlayer player, boolean keepEverything) {
		ServerPlayer next = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), player.getGameProfile(), player.clientInformation());
		next.connection = player.connection;
		next.restoreFrom(player, keepEverything);
		return next;
	}
}
