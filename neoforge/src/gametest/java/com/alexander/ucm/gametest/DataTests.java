package com.alexander.ucm.gametest;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.event.EventIndex;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.input.HeldKeys;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.store.DataKey;
import com.alexander.ucm.store.DataStore;
import com.alexander.ucm.store.ItemData;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class DataTests {
	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	private static Object value(Object holder, String key) {
		DataStore.Entry entry = PlatformHelper.getInstance().dataStore(holder).get(DataKey.active(id(key)));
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

	@GameTest(template = "empty")
	public static void spectatorsPressNoPackKeys(GameTestHelper helper) {
		Player spectator = helper.makeMockPlayer(GameType.SPECTATOR);
		HeldKeys.set(spectator, id("dash"), true);
		helper.assertTrue(value(spectator, "dash_presses") == null, "a spectator's press ran the event");
		helper.assertFalse(HeldKeys.held(spectator, id("dash")), "a spectator's key got held");
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		HeldKeys.set(player, id("dash"), true);
		helper.assertValueEqual(1.0, value(player, "dash_presses"), "runs of a survival press");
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
	public static void objectData(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper,
			"types/manager", "{\"fields\": {\"combo\": {\"type\": \"number\"}, \"names\": {\"type\": \"list<string>\"}}}",
			"data/fight", "{\"type\": \"manager\", \"default\": {\"combo\": 5}}",
			"functions/combo", """
				{"params": {"of": "entity"}, "returns": "number",
					"value": {"type": "get_field", "of": {"type": "data", "key": "fight", "of": "$of"}, "field": "combo"}}""",
			"functions/start", """
				{"params": {"of": "entity"}, "body": [
					{"type": "store", "key": "fight", "of": "$of", "value": {"type": "new_object", "data_type": "manager"}, "duration": 5}]}""",
			"functions/name", """
				{"params": {"of": "entity", "names": "list<string>"}, "body": [
					{"type": "store_field", "key": "fight", "of": "$of", "field": "names", "value": "$names"}]}""");
		DataKey fight = scripts.key(id("fight"));
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		DataStore store = PlatformHelper.getInstance().dataStore(zombie);
		helper.assertValueEqual(5.0, call(helper, scripts, "combo", zombie), "default");
		call(helper, scripts, "name", zombie, List.of("a"));
		helper.assertValueEqual("{combo=5.0, names=[a]}", store.get(fight).value().toString(), "a field stored from nothing");
		helper.assertValueEqual(-1, store.get(fight).ticks(), "ticks left on a new entry");

		call(helper, scripts, "start", zombie);
		call(helper, scripts, "name", zombie, List.of("b", "c"));
		assertError(helper, "is empty", () -> call(helper, scripts, "name", zombie, null));
		Zombie loaded = EntityType.ZOMBIE.create(helper.getLevel());
		loaded.load(zombie.saveWithoutId(new CompoundTag()));
		DataStore.Entry entry = PlatformHelper.getInstance().dataStore(loaded).get(fight);
		helper.assertTrue(entry != null, "the object was lost in the round trip");
		helper.assertValueEqual("{combo=0.0, names=[b, c]}", entry.value().toString(), "loaded object");
		helper.assertValueEqual(100, entry.ticks(), "ticks left");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void changedType(GameTestHelper helper) {
		String key = "{\"type\": \"list<manager>\"}", inner = "{\"fields\": {\"%s\": {\"type\": \"number\", \"default\": %s}}}";
		DataKey before = MoveTests.load(helper, "data/fight", key, "types/hit", inner.formatted("damage", 1), "types/manager", """
			{"fields": {"kept": {"type": "string", "default": "old"}, "gone": {"type": "number"}, "retyped": {"type": "boolean", "default": true},
				"hit": {"type": "hit"}}}""").key(id("fight"));
		DataKey after = MoveTests.load(helper, "data/fight", key, "types/hit", inner.formatted("reach", 3), "types/manager", """
			{"fields": {"kept": {"type": "string", "default": "new"}, "retyped": {"type": "number", "default": 7},
				"added": {"type": "string", "default": "x"}, "hit": {"type": "hit"}}}""").key(id("fight"));
		Object old = List.of(DataKey.defaults(before.type().element()));
		String expected = "[{kept=old, retyped=7.0, added=x, hit={reach=3.0}}]";

		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		DataStore store = PlatformHelper.getInstance().dataStore(zombie);
		store.set(before, old, 100);
		Zombie loaded = EntityType.ZOMBIE.create(helper.getLevel());
		loaded.load(zombie.saveWithoutId(new CompoundTag()));
		helper.assertValueEqual(expected, store.get(after).value().toString(), "value already in memory");
		helper.assertValueEqual(100, store.get(after).ticks(), "ticks left");
		helper.assertValueEqual(expected, PlatformHelper.getInstance().dataStore(loaded).get(after).value().toString(), "value not decoded yet");

		ItemStack stick = new ItemStack(Items.STICK);
		ItemData.set(stick, before, old, -1);
		helper.assertValueEqual(expected, ItemData.get(stick, after).value().toString(), "value on an item");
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
						"value": {"type": "add", "a": {"type": "data", "key": "world_count", "of": {"type": "world"}}, "b": 3}}
				]}"""),
			id("events/read"), JsonParser.parseString("""
				{"trigger": "entity_tick", "entities": "minecraft:pig", "actions": [
					{"type": "set", "property": "health", "of": "$this", "value": {"type": "data", "key": "world_count", "of": {"type": "world"}}}
				]}""")
		), Side.SERVER, helper.getLevel().registryAccess());
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		PlatformHelper.getInstance().dataStore(helper.getLevel().getServer()).remove(scripts.key(id("world_count")));

		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		EventIndex index = scripts.events(Triggers.ENTITY_TICK);
		index.fire(pig, 100_000);
		index.fire(pig, 100_000);
		helper.assertValueEqual(6.0f, pig.getHealth(), "pig health read from the world count");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void levelsAndWholeWorld(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper, "data/place", "{\"type\": \"number\"}",
			"functions/on_level", """
				{"params": {"of": "level", "value": "number"}, "body": [{"type": "store", "key": "place", "of": "$of", "value": "$value"}]}""",
			"functions/on_world", """
				{"params": {"value": "number"}, "body": [{"type": "store", "key": "place", "of": {"type": "world"}, "value": "$value"}]}""",
			"functions/of_level", """
				{"params": {"of": "level"}, "returns": "number", "value": {"type": "data", "key": "place", "of": "$of"}}""",
			"functions/of_world", """
				{"params": {}, "returns": "number", "value": {"type": "data", "key": "place", "of": {"type": "world"}}}""",
			"functions/of_id", """
				{"params": {}, "returns": "number", "value": {"type": "data", "key": "place", "of": {"type": "level", "level": "minecraft:overworld"}}}""");
		MinecraftServer server = helper.getLevel().getServer();
		call(helper, scripts, "on_level", server.overworld(), 1.0);
		call(helper, scripts, "on_world", 2.0);
		helper.assertValueEqual(1.0, call(helper, scripts, "of_level", server.overworld()), "value on the Overworld");
		helper.assertValueEqual(1.0, call(helper, scripts, "of_id"), "value on the Overworld by its id");
		helper.assertValueEqual(2.0, call(helper, scripts, "of_world"), "value on the whole world");
		helper.assertValueEqual(0.0, call(helper, scripts, "of_level", server.getLevel(Level.NETHER)), "value on the Nether");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void entityIdsAreStoredAndFound(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper, "data/owner", "{\"type\": \"uuid\"}",
			"functions/remember", """
				{"params": {"e": "entity", "who": "entity"}, "body": [
					{"type": "store", "key": "owner", "of": "$e", "value": {"type": "get", "property": "uuid", "of": "$who"}}]}""",
			"functions/find", """
				{"params": {"l": "level", "e": "entity"}, "returns": "entity",
					"value": {"type": "entity_by_uuid", "level": "$l", "uuid": {"type": "data", "key": "owner", "of": "$e"}}}""",
			"functions/written", """
				{"returns": "boolean", "value": {"type": "equals", "a": {"type": "data", "key": "owner", "of": {"type": "world"}},
					"b": "123e4567-e89b-12d3-a456-426614174000"}}""",
			"functions/listed", """
				{"params": {"who": "entity", "text": "string", "texts": "list<string>"}, "returns": "boolean", "value": {"type": "and",
					"a": {"type": "list_contains", "list": [{"type": "get", "property": "uuid", "of": "$who"}], "value": "$text"},
					"b": {"type": "list_contains", "list": "$texts", "value": {"type": "get", "property": "uuid", "of": "$who"}}}}""",
			"functions/through_nbt", """
				{"params": {"l": "level", "who": "entity", "tag": "nbt"}, "returns": "entity", "value": {"type": "entity_by_uuid", "level": "$l",
					"uuid": {"type": "nbt_text", "path": "owner",
						"nbt": {"type": "nbt_with", "nbt": "$tag", "path": "owner", "value": {"type": "get", "property": "uuid", "of": "$who"}}}}}""");
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1), who = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		call(helper, scripts, "remember", zombie, who);
		Zombie loaded = EntityType.ZOMBIE.create(helper.getLevel());
		loaded.load(zombie.saveWithoutId(new CompoundTag()));
		helper.assertTrue(call(helper, scripts, "find", helper.getLevel(), loaded) == who, "not found by the stored id");
		helper.assertTrue(call(helper, scripts, "find", helper.getLevel(), who) == null, "found nobody");
		helper.assertValueEqual(true, call(helper, scripts, "listed", who, who.getStringUUID(), List.of(who.getStringUUID())), "found in the lists");
		helper.assertTrue(call(helper, scripts, "through_nbt", helper.getLevel(), who, new CompoundTag()) == who, "not found by the id from NBT");

		Scripts bad = Scripts.load(Map.<ResourceLocation, JsonElement>of(
			id("data/bad"), JsonParser.parseString("{\"type\": \"uuid\", \"default\": \"nope\"}"),
			id("functions/bad"), JsonParser.parseString("""
				{"params": {"l": "level"}, "returns": "entity", "value": {"type": "entity_by_uuid", "level": "$l", "uuid": "1-2-3-4-5"}}""")),
			Side.SERVER, helper.getLevel().registryAccess());
		helper.assertValueEqual(2, bad.errors().size(), "errors, they are " + bad.errors());
		helper.succeed();
	}

	private static Object call(GameTestHelper helper, Scripts scripts, String function, Object... args) {
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		return scripts.function(id(function)).invoke(new Ctx(0, 100_000), args);
	}

	private static void assertError(GameTestHelper helper, String message, Runnable run) {
		try {
			run.run();
			helper.fail("no script error");
		} catch (ScriptException e) {
			helper.assertTrue(e.getMessage().contains(message), e.getMessage());
		}
	}

	@GameTest(template = "empty")
	public static void worldTriggers(GameTestHelper helper) {
		DataStore world = PlatformHelper.getInstance().dataStore(helper.getLevel().getServer());
		world.set(DataKey.active(id("world_total")), 4.0, 5);
		helper.assertValueEqual(4.0, world.get(DataKey.active(id("world_seen"))).value(), "what world_data_set stored on $this");
		helper.runAfterDelay(4, () -> helper.assertTrue(world.get(DataKey.active(id("world_expired"))) == null, "ran out too early"));
		helper.runAfterDelay(5, () -> {
			helper.assertValueEqual(true, world.get(DataKey.active(id("world_expired"))).value(), "what world_data_removed stored on $this");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void chunkData(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper, "data/mana", "{\"type\": \"number\"}", "data/timer", "{\"type\": \"number\"}",
			"functions/put", """
				{"params": {"level": "level", "at": "vec3"}, "body": [
					{"type": "store", "key": "mana", "of": {"type": "chunk_at", "level": "$level", "at": "$at"}, "value": 6},
					{"type": "store", "key": "timer", "of": {"type": "chunk_at", "level": "$level", "at": "$at"}, "value": 7, "duration": 1}]}""",
			"functions/read", """
				{"params": {"level": "level", "at": "vec3"}, "returns": "number",
					"value": {"type": "data", "key": "mana", "of": {"type": "chunk_at", "level": "$level", "at": "$at"}}}""",
			"functions/loaded", """
				{"params": {"level": "level", "at": "vec3"}, "returns": "boolean",
					"value": {"type": "exists", "value": {"type": "chunk_at", "level": "$level", "at": "$at"}}}""");
		ServerLevel level = helper.getLevel();
		Vec3 here = helper.absoluteVec(new Vec3(1, 1, 1)), far = new Vec3(5_000_000, 0, 0);
		LevelChunk chunk = level.getChunkAt(BlockPos.containing(here));
		chunk.setUnsaved(false);
		call(helper, scripts, "put", level, here);
		helper.assertTrue(chunk.isUnsaved(), "the chunk isn't marked unsaved");
		helper.assertValueEqual(6.0, call(helper, scripts, "read", level, here), "value on the chunk");
		helper.assertValueEqual(false, call(helper, scripts, "loaded", level, far), "chunk_at of an unloaded chunk");
		assertError(helper, "isn't loaded", () -> call(helper, scripts, "put", level, far));

		// off the server thread and without a level, then promoted like a chunk from disk
		CompoundTag saved = chunk.writeAttachmentsToNBT(level.registryAccess());
		ProtoChunk proto = CompletableFuture.supplyAsync(() -> {
			ProtoChunk read = new ProtoChunk(chunk.getPos(), UpgradeData.EMPTY, level, level.registryAccess().registryOrThrow(Registries.BIOME), null);
			read.readAttachmentsFromNBT(level.registryAccess(), saved);
			return read;
		}).join();
		DataStore loaded = PlatformHelper.getInstance().existingDataStore(new LevelChunk(level, proto, null));
		loaded.chunkLoaded();
		helper.assertValueEqual(6.0, loaded.get(DataKey.active(id("mana"))).value(), "value after saving and loading");
		helper.runAfterDelay(19, () -> {
			helper.assertTrue(value(chunk, "timer") != null, "the timer ran out early");
			helper.assertValueEqual(1, loaded.get(DataKey.active(id("timer"))).ticks(), "ticks left on the loaded chunk");
			chunk.setUnsaved(false);
		});
		helper.runAfterDelay(20, () -> {
			helper.assertTrue(value(chunk, "timer") == null, "the timer is still there");
			helper.assertTrue(loaded.get(DataKey.active(id("timer"))) == null, "the timer of the loaded chunk is still there");
			helper.assertTrue(chunk.isUnsaved(), "running out didn't mark the chunk unsaved");
			PlatformHelper.getInstance().dataStore(chunk).remove(DataKey.active(id("mana")));
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void itemData(GameTestHelper helper) {
		String key = "{\"type\": \"number\"}", held = "{\"type\": \"held_item\", \"of\": \"$of\"}";
		Scripts scripts = MoveTests.load(helper, "data/kills", key, "data/heat", key,
			"functions/put", """
				{"params": {"of": "living"}, "body": [
					{"type": "store", "key": "kills", "of": %s, "value": 3},
					{"type": "store", "key": "heat", "of": %s, "value": 9, "duration": 1}]}""".formatted(held, held),
			"functions/kills", "{\"params\": {\"of\": \"item_stack\"}, \"returns\": \"number\", \"value\": {\"type\": \"data\", \"key\": \"kills\", \"of\": \"$of\"}}",
			"functions/hot", "{\"params\": {\"of\": \"item_stack\"}, \"returns\": \"boolean\", \"value\": {\"type\": \"has_data\", \"key\": \"heat\", \"of\": \"$of\"}}",
			"functions/left", "{\"params\": {\"of\": \"item_stack\"}, \"returns\": \"number\", \"value\": {\"type\": \"data_time_left\", \"key\": \"heat\", \"of\": \"$of\"}}",
			"functions/clear", """
				{"params": {"of": "item_stack"}, "body": [{"type": "remove_data", "key": "kills", "of": "$of"}]}""");
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		assertError(helper, "there's no item", () -> call(helper, scripts, "put", zombie));
		call(helper, scripts, "clear", ItemStack.EMPTY);
		helper.assertValueEqual(0.0, call(helper, scripts, "kills", ItemStack.EMPTY), "value on an empty hand");
		helper.assertTrue(ItemStack.EMPTY.getComponents().isEmpty(), "the shared empty stack was written to");

		zombie.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
		call(helper, scripts, "put", zombie);
		ItemStack stick = zombie.getMainHandItem(), copy = stick.copy();
		helper.assertValueEqual(3.0, call(helper, scripts, "kills", stick), "value on the held item");
		helper.assertValueEqual(3.0, call(helper, scripts, "kills", copy), "value on a copy");
		helper.assertValueEqual(1.0, call(helper, scripts, "left", stick), "seconds left at first");
		helper.runAfterDelay(10, () -> helper.assertValueEqual(0.5, call(helper, scripts, "left", stick), "seconds left halfway"));
		helper.runAfterDelay(20, () -> {
			helper.assertValueEqual(false, call(helper, scripts, "hot", stick), "has_data after its time");
			helper.assertTrue(ItemStack.matches(copy, stick), "reading changed the item");
			call(helper, scripts, "clear", stick);
			helper.assertTrue(ItemStack.matches(new ItemStack(Items.STICK), stick), "leftovers on the item: " + stick.getComponentsPatch());
			helper.succeed();
		});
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

	@GameTest(template = "empty")
	public static void parkedKeepOnDeath(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		DataStore store = PlatformHelper.getInstance().dataStore(player);
		store.set(DataKey.active(id("kept")), 3.0, -1);
		store.set(DataKey.active(id("mana")), 5.0, -1);

		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		SimpleJsonResourceReloadListener.scanDirectory(helper.getLevel().getServer().getResourceManager(), "ucm", new Gson(), files);
		files.remove(id("data/kept"));
		files.remove(id("data/mana"));
		Scripts before = Scripts.current();
		Scripts.load(files, Side.SERVER, helper.getLevel().registryAccess()).install();
		ServerPlayer respawned;
		try {
			store.tick();
			respawned = respawn(helper, player, false);
		} finally {
			before.install();
		}

		helper.assertValueEqual(3.0, value(respawned, "kept"), "parked keep_on_death entry after death");
		helper.assertTrue(value(respawned, "mana") == null, "parked plain entry survived death");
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
