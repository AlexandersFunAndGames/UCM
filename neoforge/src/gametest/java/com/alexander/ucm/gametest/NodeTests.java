package com.alexander.ucm.gametest;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ScriptFunction;
import com.alexander.ucm.script.Side;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
		// a missing class, one that needs ldlib2 and a client only one
		for (String name : List.of("no.such.Thing", "com.alexander.ucm.neoforge.client.editor.EditorScreen", "net.minecraft.client.player.LocalPlayer")) {
			List<?> errors = load(helper, "functions/nothing", check.formatted("is_a", "kind", name)).errors();
			helper.assertTrue(errors.toString().contains(name), name + " isn't named: " + errors);
		}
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
		helper.assertTrue(errors.size() == 1 && errors.toString().contains("unknown table 'ucmgametest:stun'"), "the unknown table isn't named: " + errors);
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void hitboxShapes(GameTestHelper helper) {
		String file = """
			{"params": {"me": "living"}, "body": [{"type": "hitbox", "of": "$me", %s, "actions": [
				{"type": "hurt", "of": "$%s", "amount": 3},
				{"type": "store", "key": "event_start", "of": "$me", "value": {"type": "add", "a": {"type": "data", "key": "event_start", "of": "$me"}, "b": 1}}]}]}""";
		Scripts scripts = load(helper,
			"data/event_start", """
				{"type": "number"}""",
			"functions/sphere", file.formatted("\"shape\": \"sphere\", \"range\": 1.5", "target"),
			"functions/arc", file.formatted("\"shape\": \"arc\", \"range\": 3, \"angle\": 200, \"target\": \"e\"", "e"),
			"functions/box", file.formatted("\"shape\": \"box\", \"size\": {\"type\": \"vec3\", \"x\": 1, \"y\": 2, \"z\": 3}", "target"),
			"functions/count", """
				{"params": {"me": "living"}, "returns": "number", "value": {"type": "data", "key": "event_start", "of": "$me"}}""");
		// husks don't burn in daylight
		Zombie me = helper.spawnWithNoFreeWill(EntityType.HUSK, 3, 1, 3);
		// faces +z
		me.setYRot(0);
		me.setYHeadRot(0);
		Zombie beside = helper.spawnWithNoFreeWill(EntityType.HUSK, 4, 1, 3);
		Zombie ahead = helper.spawnWithNoFreeWill(EntityType.HUSK, 3, 1, 5);
		Zombie behind = helper.spawnWithNoFreeWill(EntityType.HUSK, 3, 1, 0);
		helper.spawn(EntityType.ARMOR_STAND, 3, 1, 4);

		// the armor stand is inside all three shapes and never counts
		assertHit(helper, scripts, "sphere", me, List.of(beside), List.of(ahead, behind));
		helper.assertValueEqual(1.0, call(helper, scripts, "count", me), "runs of the sphere");
		// the default angle of 90 would miss the one beside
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
		for (Zombie zombie : inside) helper.assertTrue(zombie.getHealth() < zombie.getMaxHealth(), function + " missed the one at " + helper.relativePos(zombie.blockPosition()));
		for (Zombie zombie : outside) helper.assertValueEqual(zombie.getMaxHealth(), zombie.getHealth(), function + " health at " + helper.relativePos(zombie.blockPosition()));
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
			{"params": {"e": "living"}, "body": [{"type": "add_effect", "of": "$e", "effect": "slowness", "duration": 5, "amplifier": 1}]}""", "functions/slowed", """
			{"params": {"e": "living"}, "returns": "boolean", "value": {"type": "has_effect", "of": "$e", "effect": "minecraft:slowness"}}""", "functions/clear", """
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
