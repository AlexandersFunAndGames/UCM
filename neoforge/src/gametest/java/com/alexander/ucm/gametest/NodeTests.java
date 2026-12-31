package com.alexander.ucm.gametest;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ScriptFunction;
import com.alexander.ucm.script.Side;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class NodeTests {
	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	private static Object call(GameTestHelper helper, Scripts scripts, String function, Object... args) {
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		ScriptFunction fn = scripts.function(id(function));
		helper.assertTrue(fn != null, function + " didn't load");
		return fn.invoke(new Ctx(0, 100_000), args);
	}

	private static Scripts load(GameTestHelper helper, String... pathsAndJson) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		for (int i = 0; i < pathsAndJson.length; i += 2) {
			files.put(id(pathsAndJson[i]), JsonParser.parseString(pathsAndJson[i + 1]));
		}
		return Scripts.load(files, Side.SERVER, helper.getLevel().registryAccess());
	}

	@GameTest(template = "empty")
	public static void nearbyAreaHit(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/slam", """
			{"params": {"me": "living"}, "body": [{"type": "for_each", "element": "e",
				"list": {"type": "nearby", "at": "$me", "radius": 3, "filter": "minecraft:zombie", "exclude": "$me"},
				"do": [{"type": "hurt", "of": "$e", "amount": 3}]}]}""");
		Zombie me = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		Zombie first = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 2, 1, 1);
		Zombie second = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 3);
		Zombie far = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 7, 1, 1);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 1, 2);
		call(helper, scripts, "slam", me);
		helper.assertTrue(first.getHealth() < first.getMaxHealth(), "first close zombie wasn't hit");
		helper.assertTrue(second.getHealth() < second.getMaxHealth(), "second close zombie wasn't hit");
		helper.assertValueEqual(far.getMaxHealth(), far.getHealth(), "far zombie health");
		helper.assertValueEqual(me.getMaxHealth(), me.getHealth(), "excluded zombie health");
		helper.assertValueEqual(pig.getMaxHealth(), pig.getHealth(), "filtered out pig health");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void entityKindChecks(GameTestHelper helper) {
		String check = """
			{"params": {"e": "entity"}, "returns": "boolean", "value": {"type": "%s", "of": "$e", "%s": "%s"}}""";
		Scripts scripts = load(helper,
			"functions/monster", check.formatted("is_a", "kind", "monster"),
			"functions/zombie", check.formatted("is_a", "kind", "net.minecraft.world.entity.monster.Zombie"),
			"functions/undead", check.formatted("is_type", "entity_type", "#minecraft:undead"));
		Zombie husk = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 1, 1);
		Skeleton skeleton = helper.spawnWithNoFreeWill(EntityType.SKELETON, 2, 1, 1);
		Cow cow = helper.spawnWithNoFreeWill(EntityType.COW, 1, 1, 2);
		helper.assertValueEqual(true, call(helper, scripts, "monster", husk), "a husk is a monster");
		helper.assertValueEqual(false, call(helper, scripts, "monster", cow), "a cow is a monster");
		helper.assertValueEqual(true, call(helper, scripts, "zombie", husk), "a husk is a Zombie");
		helper.assertValueEqual(true, call(helper, scripts, "undead", skeleton), "a skeleton is undead");
		helper.assertValueEqual(false, call(helper, scripts, "undead", cow), "a cow is undead");
		for (String name : List.of("no.such.Thing", "com.alexander.ucm.neoforge.client.editor.EditorScreen", "net.minecraft.client.player.LocalPlayer")) {
			List<?> errors = load(helper, "functions/nothing", check.formatted("is_a", "kind", name)).errors();
			helper.assertTrue(errors.toString().contains(name), name + " isn't named: " + errors);
		}
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void rotateAndGround(GameTestHelper helper) {
		Scripts scripts = load(helper,
			"functions/turn", """
				{"params": {"v": "vec3", "yaw": "number", "pitch": "number"}, "returns": "vec3",
					"value": {"type": "vec_rotate", "vec": "$v", "yaw": "$yaw", "pitch": "$pitch"}}""",
			"functions/ground", """
				{"params": {"level": "level", "at": "vec3", "range": "number"}, "returns": "vec3",
					"value": {"type": "ground", "level": "$level", "at": "$at", "range": "$range"}}""");
		Vec3 south = new Vec3(0, 0, 1), up = new Vec3(0, 1, 0);
		assertNear(helper, new Vec3(-1, 0, 0), call(helper, scripts, "turn", south, 90.0, 0.0), "south turned right");
		assertNear(helper, new Vec3(0, -1, 0), call(helper, scripts, "turn", south, 0.0, 90.0), "south turned down");
		assertNear(helper, up, call(helper, scripts, "turn", up, 137.0, 0.0), "up turned around");

		helper.setBlock(1, 1, 1, Blocks.STONE);
		helper.setBlock(2, 1, 1, Blocks.STONE_SLAB);
		for (int y = 0; y <= 1; y++) helper.setBlock(3, y, 1, Blocks.AIR);
		Vec3 floor = helper.absoluteVec(new Vec3(1.5, 2, 1.5));
		assertNear(helper, floor, call(helper, scripts, "ground", helper.getLevel(), floor.add(0, 2, 0), 16.0), "full block");
		assertNear(helper, floor, call(helper, scripts, "ground", helper.getLevel(), floor.add(0, -0.7, 0), 16.0), "up out of a block");
		assertNear(helper, floor.add(1, -0.5, 0), call(helper, scripts, "ground", helper.getLevel(), floor.add(1, 2, 0), 16.0), "bottom slab");
		helper.assertValueEqual(true, call(helper, scripts, "ground", helper.getLevel(), floor.add(2, 1, 0), 1.0) == null, "nothing in range over a hole");
		helper.succeed();
	}

	private static void assertNear(GameTestHelper helper, Vec3 expected, Object actual, String name) {
		helper.assertTrue(actual instanceof Vec3 v && v.distanceTo(expected) < 1e-6, name + ": expected " + expected + ", got " + actual);
	}

	@GameTest(template = "empty")
	public static void searchAndSort(GameTestHelper helper) {
		Scripts scripts = load(helper,
			"functions/sorted", """
				{"params": {"me": "living"}, "returns": "list<living>", "value": {"type": "list_sort", "element": "e", "descending": true,
					"by": {"type": "get", "property": "health", "of": "$e"},
					"list": {"type": "list_filter", "condition": {"type": "greater", "a": {"type": "get", "property": "health", "of": "$element"}, "b": 4},
						"list": {"type": "nearby", "at": "$me", "radius": 3, "filter": "minecraft:husk", "exclude": "$me"}}}}""",
			"functions/hurt_one", """
				{"params": {"me": "living"}, "returns": "list<living>", "value": {"type": "nearby", "at": "$me", "radius": 3, "max": 1, "exclude": "$me",
					"where": {"type": "less", "a": {"type": "get", "property": "health", "of": "$entity"}, "b": 10}}}""",
			"functions/player", """
				{"params": {"level": "level", "at": "vec3"}, "returns": "player",
					"value": {"type": "nearest_player", "level": "$level", "at": "$at", "radius": 2}}""");
		Zombie me = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 1, 1);
		Zombie weak = helper.spawnWithNoFreeWill(EntityType.HUSK, 2, 1, 1);
		Zombie middle = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 1, 3);
		Zombie strong = helper.spawnWithNoFreeWill(EntityType.HUSK, 3, 1, 2);
		weak.setHealth(3);
		middle.setHealth(8);
		helper.assertValueEqual(List.of(strong, middle), call(helper, scripts, "sorted", me), "filtered and sorted by health");
		middle.moveTo(helper.absoluteVec(new Vec3(1.5, 1, 3.5)));
		weak.setHealth(20);
		helper.assertValueEqual(List.of(middle), call(helper, scripts, "hurt_one", me), "the nearest match, past closer ones");

		// far above the other tests so their players don't count
		Vec3 high = helper.absoluteVec(new Vec3(1.5, 60, 1.5));
		helper.assertValueEqual(true, call(helper, scripts, "player", helper.getLevel(), high) == null, "nobody there");
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.moveTo(high);
		Object found = call(helper, scripts, "player", helper.getLevel(), high);
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.assertValueEqual(player, found, "the player");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void listChanges(GameTestHelper helper) {
		String change = """
			{"params": {"l": "list<number>"}, "returns": "%s", "value": {"type": "%s"%s}}""";
		Scripts scripts = load(helper,
			"functions/add", change.formatted("list<number>", "list_add", ", \"list\": \"$l\", \"value\": 4"),
			"functions/insert", change.formatted("list<number>", "list_add", ", \"list\": \"$l\", \"value\": 4, \"index\": 0"),
			"functions/set", change.formatted("list<number>", "list_set", ", \"list\": \"$l\", \"index\": 1, \"value\": 9"),
			"functions/remove", change.formatted("list<number>", "list_remove", ", \"list\": \"$l\", \"value\": 1"),
			"functions/remove_at", change.formatted("list<number>", "list_remove_at", ", \"list\": \"$l\", \"index\": 2"),
			"functions/contains", change.formatted("boolean", "list_contains", ", \"list\": \"$l\", \"value\": 2"),
			"functions/index", change.formatted("number", "list_index_of", ", \"list\": \"$l\", \"value\": 5"),
			"functions/join", change.formatted("list<number>", "list_join", ", \"a\": \"$l\", \"b\": \"$l\""),
			"functions/past", change.formatted("list<number>", "list_remove_at", ", \"list\": \"$l\", \"index\": 3"),
			"functions/grow", """
				{"returns": "number", "body": [{"type": "let", "name": "x", "value": []},
					{"type": "set_var", "name": "x", "value": {"type": "list_add", "list": "$x", "value": 5}}],
					"result": {"type": "list_size", "list": "$x"}}""");
		List<Double> list = List.of(1.0, 2.0, 1.0);
		helper.assertValueEqual(List.of(1.0, 2.0, 1.0, 4.0), call(helper, scripts, "add", list), "added");
		helper.assertValueEqual(List.of(4.0, 1.0, 2.0, 1.0), call(helper, scripts, "insert", list), "inserted");
		helper.assertValueEqual(List.of(1.0, 9.0, 1.0), call(helper, scripts, "set", list), "replaced");
		helper.assertValueEqual(List.of(2.0, 1.0), call(helper, scripts, "remove", list), "first equal one removed");
		helper.assertValueEqual(List.of(1.0, 2.0), call(helper, scripts, "remove_at", list), "removed at");
		helper.assertValueEqual(true, call(helper, scripts, "contains", list), "contains");
		helper.assertValueEqual(-1.0, call(helper, scripts, "index", list), "missing");
		helper.assertValueEqual(List.of(1.0, 2.0, 1.0, 1.0, 2.0, 1.0), call(helper, scripts, "join", list), "joined");
		helper.assertValueEqual(1.0, call(helper, scripts, "grow"), "a list grown from empty");
		try {
			call(helper, scripts, "past", list);
			helper.fail("removed past the end");
		} catch (ScriptException e) {
			helper.assertTrue(e.getMessage().contains("index 3 is out of range, the list size is 3"), e.getMessage());
		}
		String unknown = load(helper, "functions/bad", change.formatted("list<number>", "list_filter",
			", \"list\": \"$l\", \"condition\": {\"type\": \"exists\", \"value\": \"$nope\"}")).errors().toString();
		helper.assertTrue(unknown.contains("$nope"), "the unknown variable isn't named: " + unknown);
		String outside = load(helper, "functions/bad", change.formatted("number", "list_index_of",
			", \"list\": {\"type\": \"list_filter\", \"list\": \"$l\", \"condition\": true}, \"value\": \"$element\"")).errors().toString();
		helper.assertTrue(outside.contains("there's no variable $element"), "$element leaks out: " + outside);
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void missingValues(GameTestHelper helper) {
		String at = "{\"type\": \"ground\", \"level\": \"$level\", \"at\": {\"type\": \"vec3\", \"y\": 100000}, \"range\": 1}";
		Scripts scripts = load(helper,
			"data/spot", "{\"type\": \"vec3\"}",
			"data/seen", "{\"type\": \"list<string>\"}",
			"functions/add", "{\"params\": {\"level\": \"level\"}, \"returns\": \"vec3\", \"value\": {\"type\": \"vec_add\", \"b\": {\"type\": \"vec3\"}, \"a\": " + at + "}}",
			"functions/exists", "{\"params\": {\"level\": \"level\"}, \"returns\": \"boolean\", \"body\": [{\"type\": \"let\", \"name\": \"g\", \"value\": " + at
				+ "}], \"result\": {\"type\": \"exists\", \"value\": \"$g\"}}",
			"functions/contains", """
				{"params": {"me": "living", "level": "level"}, "returns": "boolean", "value": {"type": "list_contains",
					"list": {"type": "data", "key": "seen", "of": "$me"},
					"value": "minecraft:stone"}}""",
			"functions/store", "{\"params\": {\"level\": \"level\", \"me\": \"living\"}, \"body\": [{\"type\": \"store\", \"key\": \"spot\", \"of\": \"$me\", \"value\": "
				+ at + "}]}");
		Zombie me = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 1, 1);
		assertScriptError(helper, "the value is empty", () -> call(helper, scripts, "add", helper.getLevel()));
		assertScriptError(helper, "the value is empty", () -> call(helper, scripts, "store", helper.getLevel(), me));
		helper.assertValueEqual(false, call(helper, scripts, "exists", helper.getLevel()), "a missing vector in a variable");
		helper.assertValueEqual(false, call(helper, scripts, "contains", me, helper.getLevel()), "nothing in a list nobody set");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void objects(GameTestHelper helper) {
		String made = "{\"type\": \"new_object\", \"data_type\": \"manager\"}";
		String get = """
			{"params": {"o": "manager"}, "returns": "%s", "value": {"type": "get_field", "of": "$o", "field": "%s"}}""";
		String with = """
			{"params": {"o": "manager"}, "returns": "manager", "value": {"type": "with_field", "of": "$o", "field": "%s", "value": %s}}""";
		Scripts scripts = load(helper,
			"types/hit", "{\"fields\": {\"damage\": {\"type\": \"number\", \"default\": 4}}}",
			"types/manager", """
				{"fields": {
					"combo": {"type": "number", "default": 2}, "ready": {"type": "boolean", "default": true}, "name": {"type": "string"},
					"moves": {"type": "list<string>", "default": ["slash"]}, "last": {"type": "hit", "default": {}}, "hits": {"type": "map<ucmgametest:hit>"}}}""",
			"functions/made", "{\"returns\": \"manager\", \"value\": %s}".formatted(made),
			"functions/combo", get.formatted("number", "combo"),
			"functions/ready", get.formatted("boolean", "ready"),
			"functions/moves", get.formatted("list<string>", "moves"),
			"functions/last", get.formatted("hit", "last"),
			"functions/set_combo", with.formatted("combo", "{\"type\": \"add\", \"a\": {\"type\": \"get_field\", \"of\": \"$o\", \"field\": \"combo\"}, \"b\": 1}"),
			"functions/set_name", with.formatted("name", "\"boss\""),
			"functions/set_empty", with.formatted("name", "{\"type\": \"map_get\", \"map\": {\"type\": \"new_map\", \"holds\": \"string\"}, \"key\": \"a\"}"));
		Object fresh = call(helper, scripts, "made");
		String defaults = "{combo=2.0, ready=true, name=, moves=[slash], last={damage=4.0}, hits={}}";
		helper.assertValueEqual(defaults, fresh.toString(), "defaults");
		helper.assertValueEqual(2.0, call(helper, scripts, "combo", fresh), "number field");
		helper.assertValueEqual(true, call(helper, scripts, "ready", fresh), "boolean field");
		helper.assertValueEqual(List.of("slash"), call(helper, scripts, "moves", fresh), "list field");
		helper.assertValueEqual(Map.of("damage", 4.0), call(helper, scripts, "last", fresh), "object field");
		helper.assertValueEqual(3.0, call(helper, scripts, "combo", call(helper, scripts, "set_combo", fresh)), "changed copy");
		helper.assertValueEqual(defaults.replace("name=", "name=boss"), call(helper, scripts, "set_name", fresh).toString(), "copy with a name");
		helper.assertValueEqual(defaults, fresh.toString(), "the source object");
		for (String function : List.of("combo", "set_combo")) assertScriptError(helper, "is empty", () -> call(helper, scripts, function, (Object) null));
		assertScriptError(helper, "no value", () -> call(helper, scripts, "set_empty", fresh));
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void maps(GameTestHelper helper) {
		String change = """
			{"params": {"m": "map<number>"}, "returns": "%s", "value": {"type": "%s", "map": "$m"%s}}""";
		Scripts scripts = load(helper,
			"functions/set", change.formatted("map<number>", "map_set", ", \"key\": \"a\", \"value\": 9"),
			"functions/get", change.formatted("number", "map_get", ", \"key\": \"a\""),
			"functions/or", change.formatted("number", "map_get", ", \"key\": \"z\", \"default\": 7"),
			"functions/missing", change.formatted("number", "map_get", ", \"key\": \"z\""),
			"functions/has", change.formatted("boolean", "map_has", ", \"key\": \"a\""),
			"functions/remove", change.formatted("map<number>", "map_remove", ", \"key\": \"a\""),
			"functions/size", change.formatted("number", "map_size", ""),
			"functions/keys", change.formatted("list<string>", "map_keys", ""),
			"functions/values", change.formatted("list<number>", "map_values", ""),
			"functions/no_text", """
				{"returns": "boolean", "value": {"type": "exists", "value": {"type": "map_get", "map": {"type": "new_map", "holds": "string"}, "key": "z"}}}""",
			"functions/threat", """
				{"params": {"who": "entity"}, "returns": "map<number>", "body": [{"type": "let", "name": "m", "value": {"type": "new_map", "holds": "number"}},
					{"type": "set_var", "name": "m", "value": {"type": "map_set", "map": "$m", "key": "$who", "value": 5}}],
					"result": "$m"}""",
			"functions/found", """
				{"params": {"l": "level", "u": "string"}, "returns": "entity", "value": {"type": "entity_by_uuid", "level": "$l", "uuid": "$u"}}""",
			"functions/hold", """
				{"params": {"e": "entity", "k": "string"}, "returns": "map<entity>", "value": {"type": "map_set", "map": {"type": "new_map", "holds": "entity"}, "key": "$k", "value": "$e"}}""",
			"functions/by_entity", """
				{"params": {"e": "entity"}, "returns": "map<number>", "value": {"type": "map_set", "map": {"type": "new_map", "holds": "number"}, "key": "$e", "value": 1}}""");
		Map<String, Double> map = new LinkedHashMap<>();
		map.put("b", 2.0);
		map.put("a", 1.0);
		map.put("c", 3.0);
		Object set = call(helper, scripts, "set", map);
		helper.assertValueEqual("{b=2.0, a=9.0, c=3.0}", set.toString(), "set");
		helper.assertValueEqual(1.0, call(helper, scripts, "get", map), "get");
		helper.assertValueEqual(7.0, call(helper, scripts, "or", map), "default");
		helper.assertValueEqual(true, call(helper, scripts, "has", map), "has");
		helper.assertValueEqual("{b=2.0, c=3.0}", call(helper, scripts, "remove", map).toString(), "removed");
		helper.assertValueEqual(3.0, call(helper, scripts, "size", map), "size");
		helper.assertValueEqual(List.of("b", "a", "c"), call(helper, scripts, "keys", map), "keys");
		helper.assertValueEqual(List.of(2.0, 1.0, 3.0), call(helper, scripts, "values", map), "values");
		helper.assertValueEqual("{b=2.0, a=1.0, c=3.0}", map.toString(), "the source map");
		helper.assertValueEqual(false, call(helper, scripts, "no_text"), "missing text");
		assertScriptError(helper, "\"z\"", () -> call(helper, scripts, "missing", map));

		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		helper.assertValueEqual(Map.of(zombie.getStringUUID(), 5.0), call(helper, scripts, "threat", zombie), "entity key");
		helper.assertTrue(call(helper, scripts, "found", helper.getLevel(), zombie.getStringUUID()) == zombie, "not found by uuid");
		helper.assertTrue(call(helper, scripts, "found", helper.getLevel(), "nonsense") == null, "found nonsense");
		helper.assertTrue(call(helper, scripts, "found", helper.getLevel(), null) == null, "found an empty uuid");

		assertScriptError(helper, "no value", () -> call(helper, scripts, "hold", null, "a"));
		assertScriptError(helper, "key is empty", () -> call(helper, scripts, "hold", zombie, ""));
		assertScriptError(helper, "key is empty", () -> call(helper, scripts, "by_entity", (Object) null));
		String bad = load(helper, "functions/bad", change.formatted("boolean", "map_has", ", \"key\": 1")).errors().toString();
		helper.assertTrue(bad.contains("To Text"), "a number key: " + bad);
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void emptyText(GameTestHelper helper) {
		String missing = "{\"type\": \"map_get\", \"map\": {\"type\": \"new_map\", \"holds\": \"string\"}, \"key\": \"nope\"}";
		Scripts scripts = load(helper,
			"functions/run", "{\"body\": [{\"type\": \"command\", \"command\": " + missing + "}]}",
			"functions/attack", "{\"params\": {\"p\": \"player\"}, \"body\": [{\"type\": \"start_attack\", \"of\": \"$p\", \"attack\": " + missing + "}]}");
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		assertScriptError(helper, "the value is empty", () -> call(helper, scripts, "run"));
		assertScriptError(helper, "the value is empty", () -> call(helper, scripts, "attack", player));
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void nonFinitePoints(GameTestHelper helper) {
		Scripts scripts = load(helper,
			"functions/push", """
				{"params": {"e": "living", "from": "vec3"}, "body": [{"type": "knockback", "of": "$e", "strength": 0.5, "from": "$from"}]}""",
			"functions/look", """
				{"params": {"m": "mob", "at": "vec3"}, "body": [{"type": "look_at", "of": "$m", "at": "$at"}]}""");
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		for (double bad : new double[]{Double.NaN, Double.POSITIVE_INFINITY}) {
			Vec3 point = new Vec3(bad, 0, 0);
			assertScriptError(helper, "from can't be", () -> call(helper, scripts, "push", zombie, point));
			assertScriptError(helper, "at can't be", () -> call(helper, scripts, "look", zombie, point));
		}
		helper.runAfterDelay(5, () -> {
			Vec3 motion = zombie.getDeltaMovement();
			helper.assertTrue(Double.isFinite(motion.x) && Double.isFinite(motion.y) && Double.isFinite(motion.z), "motion is " + motion);
			helper.assertTrue(Float.isFinite(zombie.getYRot()) && Float.isFinite(zombie.getXRot()) && Float.isFinite(zombie.yHeadRot),
				"rotation is " + zombie.getYRot() + " " + zombie.getXRot() + " " + zombie.yHeadRot);
			helper.succeed();
		});
	}

	// the template is all air, mobs fall to 0
	private static void wallOff(GameTestHelper helper, int x, int z) {
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (dx != 0 || dz != 0) {
					helper.setBlock(x + dx, 0, z + dz, Blocks.STONE);
					helper.setBlock(x + dx, 1, z + dz, Blocks.STONE);
				}
				helper.setBlock(x + dx, 2, z + dz, Blocks.STONE);
			}
		}
	}

	private static Vec3 spot(GameTestHelper helper, int x, int z) {
		return helper.absoluteVec(new Vec3(x + 0.5, 0, z + 0.5));
	}

	@GameTest(template = "empty", timeoutTicks = 260)
	public static void moveToSearches(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/walk", """
			{"params": {"m": "mob", "to": "vec3"}, "body": [{"type": "move_to", "of": "$m", "to": "$to"}]}""");
		wallOff(helper, 6, 4);
		Husk husk = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 1, 4);
		int[] searches = {0};
		GroundPathNavigation counting = new GroundPathNavigation(husk, helper.getLevel()) {
			@Override
			protected Path createPath(Set<BlockPos> targets, int offset, boolean above, int accuracy, float range) {
				Path found = super.createPath(targets, offset, above, accuracy, range);
				if (found != null && found != path) searches[0]++;
				return found;
			}
		};
		ObfuscationReflectionHelper.setPrivateValue(Mob.class, husk, counting, "navigation");
		Vec3 walled = spot(helper, 6, 4), open = spot(helper, 1, 1);
		int[] ticks = {0};
		helper.onEachTick(() -> {
			int tick = ++ticks[0];
			if (tick <= 10) return;
			if (tick <= 110) {
				call(helper, scripts, "walk", husk, walled);
				return;
			}
			if (tick == 111) {
				helper.assertTrue(searches[0] >= 1 && searches[0] <= 6, searches[0] + " searches in 100 ticks");
				helper.assertTrue(husk.distanceToSqr(walled) < 9, "didn't walk up to the wall, " + husk.position());
			}
			call(helper, scripts, "walk", husk, open);
			if (husk.distanceToSqr(open) < 1) helper.succeed();
		});
	}

	@GameTest(template = "empty", timeoutTicks = 200)
	public static void canReach(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/reach", """
			{"params": {"m": "mob", "to": "vec3"}, "returns": "boolean", "value": {"type": "can_reach", "of": "$m", "to": "$to"}}""");
		wallOff(helper, 6, 4);
		Husk husk = helper.spawnWithNoFreeWill(EntityType.HUSK, 1, 1, 4);
		Vec3 walled = spot(helper, 6, 4), open = spot(helper, 1, 7), walk = spot(helper, 2, 1);
		Spider spider = helper.spawnWithNoFreeWill(EntityType.SPIDER, 4, 1, 1);
		Vec3[] stood = {null};
		helper.runAfterDelay(10, () -> {
			stood[0] = spider.position();
			// like one that has walked before
			spider.getNavigation().setSpeedModifier(1);
			call(helper, scripts, "reach", spider, open);
			helper.assertTrue(husk.getNavigation().moveTo(walk.x, walk.y, walk.z, 1), "no walk to start with");
			Path path = husk.getNavigation().getPath();
			helper.assertValueEqual(true, call(helper, scripts, "reach", husk, open), "can reach an open spot");
			helper.assertValueEqual(false, call(helper, scripts, "reach", husk, walled), "can reach into the box");
			helper.assertTrue(husk.getNavigation().getPath() == path, "asking changed the walk");
			helper.assertValueEqual(BlockPos.containing(walk), husk.getNavigation().getTargetPos(), "walk target after asking");
			helper.succeedWhen(() -> {
				helper.assertTrue(helper.getTick() >= 50, "waiting on the spider");
				helper.assertTrue(spider.distanceToSqr(stood[0]) < 0.25, "asking moved the spider to " + spider.position());
				helper.assertTrue(husk.distanceToSqr(walk) < 3, "still walking, " + husk.position());
			});
		});
	}

	@GameTest(template = "empty", timeoutTicks = 100)
	public static void findSpotAndStrafe(GameTestHelper helper) {
		String find = """
			{"params": {"m": "mob", "from": "vec3"}, "returns": "vec3", "value": {"type": "find_spot", "of": "$m", "direction": "%s", "from": "$from", "distance": 3}}""";
		Scripts scripts = load(helper, "functions/away", find.formatted("away"), "functions/toward", find.formatted("toward"),
			"functions/around", find.formatted("around"), "functions/strafe", """
				{"params": {"m": "mob"}, "body": [{"type": "strafe", "of": "$m", "sideways": 1}]}""");
		Husk husk = helper.spawnWithNoFreeWill(EntityType.HUSK, 4, 1, 4);
		Slime slime = helper.spawnWithNoFreeWill(EntityType.SLIME, 1, 1, 1);
		husk.setYRot(0);
		Vec3 from = spot(helper, 2, 4);
		Vec3[] start = {null};
		helper.runAfterDelay(10, () -> {
			for (String direction : List.of("away", "toward", "around")) {
				int found = 0;
				for (int i = 0; i < 20; i++) {
					Vec3 to = (Vec3) call(helper, scripts, direction, husk, from);
					if (to == null) continue;
					found++;
					if (direction.equals("away")) {
						helper.assertTrue(to.distanceToSqr(from) >= husk.distanceToSqr(from), "away gave a closer spot, " + to);
					}
				}
				helper.assertTrue(found > 0, "never found a spot " + direction);
			}
			start[0] = husk.position();
		});
		// onEachTick can't be added from inside a delayed step
		helper.onEachTick(() -> {
			if (start[0] != null) call(helper, scripts, "strafe", husk);
		});
		helper.runAfterDelay(30, () -> {
			// looking south, so right is west
			helper.assertTrue(husk.getX() < start[0].x - 0.7 && Math.abs(husk.getZ() - start[0].z) < 0.3,
				"strafed from " + start[0] + " to " + husk.position());
			assertScriptError(helper, "can't look for a spot", () -> call(helper, scripts, "away", slime, from));
			start[0] = null;
		});
		Vec3[] stopped = {null};
		helper.runAfterDelay(42, () -> stopped[0] = husk.position());
		helper.runAfterDelay(52, () -> {
			helper.assertTrue(husk.position().distanceTo(stopped[0]) < 0.05, "still sliding from " + stopped[0] + " to " + husk.position());
			helper.succeed();
		});
	}

	@GameTest(template = "empty", timeoutTicks = 100)
	public static void fightChecks(GameTestHelper helper) {
		String side = """
			{"params": {"e": "entity", "p": "vec3"}, "returns": "boolean", "value": {"type": "on_side", "of": "$e", "point": "$p", "side": "%s"}}""";
		Scripts scripts = load(helper, "functions/front", side.formatted("front"), "functions/back", side.formatted("back"),
			"functions/left", side.formatted("left"), "functions/right", side.formatted("right"), "functions/angle", """
				{"params": {"e": "entity", "p": "vec3"}, "returns": "number", "value": {"type": "angle_to", "of": "$e", "point": "$p"}}""",
			"functions/fighting", """
				{"params": {"e": "living"}, "returns": "boolean", "value": {"type": "in_combat", "of": "$e", "seconds": 1}}""",
			"functions/ally", """
				{"params": {"a": "entity", "b": "entity"}, "returns": "boolean", "value": {"type": "is_ally", "a": "$a", "b": "$b"}}""");
		// a zombie can catch fire in the sun and then the hit below does nothing
		Zombie me = helper.spawnWithNoFreeWill(EntityType.HUSK, 4, 1, 4);
		Zombie other = helper.spawnWithNoFreeWill(EntityType.HUSK, 2, 1, 2);
		Zombie idle = helper.spawnWithNoFreeWill(EntityType.HUSK, 6, 1, 6);
		me.setYRot(0);
		me.setYBodyRot(0);
		me.setYHeadRot(0);
		List<String> sides = List.of("front", "right", "back", "left");
		List<Vec3> points = List.of(me.position().add(0, 0, 2), me.position().add(-2, 0, 0), me.position().add(0, 0, -2), me.position().add(2, 0, 0));
		for (int i = 0; i < 4; i++) {
			for (int j = 0; j < 4; j++) {
				helper.assertValueEqual(i == j, call(helper, scripts, sides.get(j), me, points.get(i)), sides.get(j) + " for the " + sides.get(i) + " point");
			}
		}
		helper.assertTrue(Math.abs((double) call(helper, scripts, "angle", me, points.get(1)) - 90) < 0.01, "angle to the right");
		helper.assertTrue(Math.abs((double) call(helper, scripts, "angle", me, points.get(3)) + 90) < 0.01, "angle to the left");

		Wolf wolf = helper.spawnWithNoFreeWill(EntityType.WOLF, 1, 1, 6);
		Player owner = helper.makeMockServerPlayerInLevel();
		wolf.tame(owner);
		helper.assertValueEqual(true, call(helper, scripts, "ally", wolf, owner), "pet and owner");
		helper.assertValueEqual(true, call(helper, scripts, "ally", owner, wolf), "owner and pet");
		helper.assertValueEqual(false, call(helper, scripts, "ally", me, owner), "zombie and player");

		helper.runAfterDelay(2, () -> {
			helper.assertValueEqual(false, call(helper, scripts, "fighting", me), "in combat before any hit");
			me.hurt(helper.getLevel().damageSources().mobAttack(other), 1);
			helper.assertValueEqual(true, call(helper, scripts, "fighting", me), "the one hurt");
			helper.assertValueEqual(true, call(helper, scripts, "fighting", other), "the attacker");
			helper.assertValueEqual(false, call(helper, scripts, "fighting", idle), "a bystander");
		});
		helper.runAfterDelay(30, () -> {
			helper.assertValueEqual(false, call(helper, scripts, "fighting", me), "in combat after the time");
			helper.succeed();
		});
	}

	private static void assertScriptError(GameTestHelper helper, String message, Runnable run) {
		try {
			run.run();
			helper.fail("no script error");
		} catch (ScriptException e) {
			helper.assertTrue(e.getMessage().contains(message), e.getMessage());
		}
	}

	@GameTest(template = "empty")
	public static void newList(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/sum", """
			{"returns": "number", "body": [{"type": "let", "name": "x", "value": {"type": "new_list", "holds": "number"}},
				{"type": "set_var", "name": "x", "value": {"type": "list_add", "list": "$x", "value": 5}}],
				"result": {"type": "add", "a": {"type": "list_get", "list": "$x", "index": 0}, "b": 1}}""");
		helper.assertValueEqual(6.0, call(helper, scripts, "sum"), "a number from a list grown from nothing");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void tableLookup(GameTestHelper helper) {
		String find = """
			{"params": {"e": "entity"}, "returns": "number", "value": {"type": "lookup", "table": "stun", "of": "$e"%s}}""";
		String entries = "\"entries\": {\"zombie\": 0.25, \"#minecraft:undead\": 0.5}}";
		Scripts scripts = load(helper,
			"tables/stun", "{\"keys\": \"entity\", \"type\": \"number\", \"default\": 0.1, " + entries,
			"tables/bare", "{\"keys\": \"entity\", \"type\": \"number\", " + entries,
			"tables/armor", """
				{"keys": "item", "type": "string", "default": "none", "entries": {"#minecraft:swords": "sharp"}}""",
			"functions/first", find.formatted(""),
			"functions/sum", find.formatted(", \"combine\": \"sum\""),
			"functions/known", """
				{"params": {"e": "entity"}, "returns": "boolean", "value": {"type": "exists", "value": {"type": "lookup", "table": "bare", "of": "$e"}}}""",
			"functions/bare", find.formatted("").replace("stun", "bare"),
			"functions/item", """
				{"params": {"i": "item_stack"}, "returns": "string", "value": {"type": "lookup", "table": "armor", "of": "$i"}}""");
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		Skeleton skeleton = helper.spawnWithNoFreeWill(EntityType.SKELETON, 2, 1, 1);
		Cow cow = helper.spawnWithNoFreeWill(EntityType.COW, 1, 1, 2);
		helper.assertValueEqual(0.25, call(helper, scripts, "first", zombie), "own entry");
		helper.assertValueEqual(0.75, call(helper, scripts, "sum", zombie), "own entry and tag");
		helper.assertValueEqual(0.5, call(helper, scripts, "first", skeleton), "tag entry");
		helper.assertValueEqual(0.1, call(helper, scripts, "sum", cow), "default");
		helper.assertValueEqual(true, call(helper, scripts, "known", zombie), "an entry exists");
		helper.assertValueEqual(false, call(helper, scripts, "known", cow), "no match without a default exists");
		helper.assertValueEqual("sharp", call(helper, scripts, "item", new ItemStack(Items.IRON_SWORD)), "item tag");
		try {
			call(helper, scripts, "bare", cow);
			helper.fail("nothing went through as a number");
		} catch (ScriptException e) {
			helper.assertTrue(e.getMessage().contains("ucmgametest:bare"), "the table isn't named: " + e.getMessage());
		}
		List<?> errors = load(helper, "functions/gone", find.formatted("")).errors();
		helper.assertTrue(errors.size() == 1 && errors.toString().contains("unknown table 'ucmgametest:stun'"),
			"the unknown table isn't named: " + errors);
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void hitboxShapes(GameTestHelper helper) {
		String file = """
			{"params": {"me": "living"}, "body": [{"type": "hitbox", "of": "$me", %s, "actions": [
				{"type": "hurt", "of": "$%s", "amount": 3},
				{"type": "store", "key": "event_start", "of": "$me", "value": {"type": "add",
					"a": {"type": "data", "key": "event_start", "of": "$me"}, "b": 1}}]}]}""";
		Scripts scripts = load(helper,
			"data/event_start", """
				{"type": "number"}""",
			"functions/sphere", file.formatted("\"shape\": \"sphere\", \"range\": 1.5", "target"),
			"functions/arc", file.formatted("\"shape\": \"arc\", \"range\": 3, \"angle\": 200, \"target\": \"e\"", "e"),
			"functions/box", file.formatted("\"shape\": \"box\", \"size\": {\"type\": \"vec3\", \"x\": 1, \"y\": 2, \"z\": 3}", "target"),
			"functions/count", """
				{"params": {"me": "living"}, "returns": "number", "value": {"type": "data", "key": "event_start", "of": "$me"}}""");
		Zombie me = helper.spawnWithNoFreeWill(EntityType.HUSK, 3, 1, 3);
		me.setYRot(0);
		me.setYHeadRot(0);
		Zombie beside = helper.spawnWithNoFreeWill(EntityType.HUSK, 4, 1, 3);
		Zombie ahead = helper.spawnWithNoFreeWill(EntityType.HUSK, 3, 1, 5);
		Zombie behind = helper.spawnWithNoFreeWill(EntityType.HUSK, 3, 1, 0);
		helper.spawn(EntityType.ARMOR_STAND, 3, 1, 4);

		assertHit(helper, scripts, "sphere", me, List.of(beside), List.of(ahead, behind));
		helper.assertValueEqual(1.0, call(helper, scripts, "count", me), "runs of the sphere");
		assertHit(helper, scripts, "arc", me, List.of(ahead, beside), List.of(behind));
		assertHit(helper, scripts, "box", me, List.of(ahead), List.of(beside, behind));
		helper.assertValueEqual(4.0, call(helper, scripts, "count", me), "runs of all three");
		helper.succeed();
	}

	private static void assertHit(GameTestHelper helper, Scripts scripts, String function, Zombie me, List<Zombie> inside, List<Zombie> outside) {
		for (List<Zombie> zombies : List.of(inside, outside)) {
			for (Zombie zombie : zombies) {
				zombie.setHealth(zombie.getMaxHealth());
				zombie.invulnerableTime = 0;
			}
		}
		call(helper, scripts, function, me);
		for (Zombie zombie : inside)
			helper.assertTrue(zombie.getHealth() < zombie.getMaxHealth(),
				function + " missed the one at " + helper.relativePos(zombie.blockPosition()));
		for (Zombie zombie : outside)
			helper.assertValueEqual(zombie.getMaxHealth(), zombie.getHealth(), function + " health at " + helper.relativePos(zombie.blockPosition()));
		helper.assertValueEqual(me.getMaxHealth(), me.getHealth(), function + " owner health");
	}

	@GameTest(template = "empty")
	public static void hitboxSkipsAllies(GameTestHelper helper) {
		String file = """
			{"params": {"me": "living"}, "body": [{"type": "hitbox", "of": "$me", "shape": "sphere", "range": 1.5, %s"actions": [
				{"type": "hurt", "of": "$target", "amount": 3}]}]}""";
		Scripts scripts = load(helper, "functions/others", file.formatted(""), "functions/everyone", file.formatted("\"allies\": true, "));
		Zombie me = helper.spawnWithNoFreeWill(EntityType.HUSK, 3, 1, 3);
		Zombie ally = helper.spawnWithNoFreeWill(EntityType.HUSK, 4, 1, 3), other = helper.spawnWithNoFreeWill(EntityType.HUSK, 2, 1, 3);
		Scoreboard scoreboard = helper.getLevel().getScoreboard();
		PlayerTeam team = scoreboard.addPlayerTeam("ucm_block");
		scoreboard.addPlayerToTeam(me.getScoreboardName(), team);
		scoreboard.addPlayerToTeam(ally.getScoreboardName(), team);
		assertHit(helper, scripts, "others", me, List.of(other), List.of(ally));
		assertHit(helper, scripts, "everyone", me, List.of(other, ally), List.of());
		scoreboard.removePlayerTeam(team);
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void stunNode(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/stun", """
			{"params": {"e": "living"}, "body": [{"type": "stun", "of": "$e", "ticks": 3}]}""", "functions/stunned", """
			{"params": {"e": "living"}, "returns": "boolean", "value": {"type": "is_stunned", "of": "$e"}}""");
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		call(helper, scripts, "stun", zombie);
		helper.assertValueEqual(true, call(helper, scripts, "stunned", zombie), "is_stunned after stun");
		helper.runAfterDelay(4, () -> {
			helper.assertValueEqual(false, call(helper, scripts, "stunned", zombie), "is_stunned once the ticks are over");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void addAndRemoveEffect(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/slow", """
			{"params": {"e": "living"}, "body": [{"type": "add_effect", "of": "$e", "effect": "slowness", "duration": 5, "amplifier": 1}]}""",
				"functions/slowed", """
			{"params": {"e": "living"}, "returns": "boolean", "value": {"type": "has_effect", "of": "$e", "effect": "minecraft:slowness"}}""",
				"functions/clear", """
			{"params": {"e": "living"}, "body": [{"type": "remove_effect", "of": "$e", "effect": "minecraft:slowness"}]}""");
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		call(helper, scripts, "slow", pig);
		helper.assertValueEqual(true, call(helper, scripts, "slowed", pig), "has slowness after add_effect");
		helper.assertValueEqual(100, pig.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getDuration(), "5 seconds in ticks");
		helper.assertValueEqual(1, pig.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getAmplifier(), "amplifier");
		call(helper, scripts, "clear", pig);
		helper.assertValueEqual(false, call(helper, scripts, "slowed", pig), "has slowness after remove_effect");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void commandAsEntity(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/place", """
			{"params": {"e": "entity"}, "body": [{"type": "command", "command": "setblock ~ ~2 ~ minecraft:gold_block", "as": "$e"}]}""");
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		call(helper, scripts, "place", pig);
		helper.assertBlockPresent(Blocks.GOLD_BLOCK, 1, 3, 1);
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void spawnReturnsEntity(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/summon", """
			{"params": {"level": "level", "at": "vec3"}, "body": [
				{"type": "let", "name": "z", "value": {"type": "spawn", "entity": "minecraft:zombie", "level": "$level", "at": "$at"}},
				{"type": "set", "property": "glowing", "of": "$z", "value": true}]}""");
		Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
		call(helper, scripts, "summon", helper.getLevel(), at);
		List<Zombie> zombies = helper.getLevel().getEntitiesOfClass(Zombie.class, new AABB(at, at).inflate(0.5));
		helper.assertValueEqual(1, zombies.size(), "zombies at the spawn point");
		helper.assertTrue(zombies.get(0).hasGlowingTag(), "follow-up action didn't reach the spawned zombie");
		helper.succeed();
	}
}
