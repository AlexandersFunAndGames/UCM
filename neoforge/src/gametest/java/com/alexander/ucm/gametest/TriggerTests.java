package com.alexander.ucm.gametest;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.event.EventIndex;
import com.alexander.ucm.event.ScriptEvent;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class TriggerTests {
	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	private static ScriptEvent event(Trigger trigger, String file) {
		return trigger.events().all().stream().filter(e -> e.file().equals(id(file))).findFirst()
			.orElseThrow(() -> new IllegalStateException(file + " isn't loaded"));
	}

	@GameTest(template = "empty")
	public static void zombieJump(GameTestHelper helper) {
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 3, 1, 3);
		zombie.setDeltaMovement(0.2, 0, 0.1);
		// 0.8 after one tick of gravity and drag
		double expected = (0.8 - 0.08) * 0.98;
		helper.succeedWhen(() -> {
			Vec3 motion = zombie.getDeltaMovement();
			helper.assertTrue(Math.abs(motion.y - expected) < 0.001, "zombie motion y is " + motion.y + ", waiting for " + expected);
			helper.assertTrue(Math.abs(motion.x) > 0.01 && Math.abs(motion.z) > 0.01, "setting motion_y lost the horizontal motion " + motion);
			helper.assertTrue(pig.getDeltaMovement().y < 0.1, "pig jumped too, motion y " + pig.getDeltaMovement().y);
		});
	}

	// own batch, another test's cow would be counted too
	@GameTest(template = "empty", batch = "ucm_join")
	public static void joinEvent(GameTestHelper helper) {
		ScriptEvent broken = event(Triggers.ENTITY_JOIN, "events/join_broken");
		int before = broken.failures();
		Cow first = helper.spawnWithNoFreeWill(EntityType.COW, 1, 1, 1);
		Cow second = helper.spawnWithNoFreeWill(EntityType.COW, 3, 1, 3);
		helper.runAfterDelay(5, () -> {
			helper.assertValueEqual(before + 2, broken.failures(), "broken event runs once per cow");
			helper.assertTrue(first.isNoGravity() && second.isNoGravity(), "join_float still ran after join_broken failed");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void eventBudget(GameTestHelper helper) {
		Scripts scripts = Scripts.load(Map.<ResourceLocation, JsonElement>of(
			id("events/forever"), JsonParser.parseString("""
				{"trigger": "entity_tick", "entities": "minecraft:pig", "priority": 10, "actions": [{"type": "while", "condition": true, "do": []}]}"""),
			id("events/nan"), JsonParser.parseString("""
				{"trigger": "entity_tick", "entities": "minecraft:pig", "priority": 5,
					"actions": [{"type": "set", "property": "health", "of": "$this", "value": {"type": "divide", "a": 0, "b": 0}}]}"""),
			id("events/good"), JsonParser.parseString("""
				{"trigger": "entity_tick", "entities": "minecraft:pig", "actions": [{"type": "set", "property": "health", "of": "$this", "value": 5}]}""")
		), Side.SERVER, helper.getLevel().registryAccess());
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		EventIndex index = scripts.events(Triggers.ENTITY_TICK);
		ScriptEvent forever = index.all().get(0), nan = index.all().get(1);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		index.fire(pig, 100_000);
		helper.runAfterDelay(1, () -> {
			index.fire(pig, 100_000);
			helper.assertValueEqual(2, forever.failures(), "budget failures");
			helper.assertValueEqual(2, nan.failures(), "NaN health failures");
			helper.assertValueEqual(5.0f, pig.getHealth(), "good event still runs after the budget runs out");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void clientOnlyNode(GameTestHelper helper) {
		Scripts scripts = Scripts.load(Map.<ResourceLocation, JsonElement>of(
			id("events/client"), JsonParser.parseString("""
				{"trigger": "entity_tick", "actions": [{"type": "ucmgametest:client_only"}]}"""),
			id("events/good"), JsonParser.parseString("""
				{"trigger": "entity_tick", "entities": "minecraft:pig", "actions": [{"type": "set", "property": "health", "of": "$this", "value": 5}]}""")
		), Side.SERVER, helper.getLevel().registryAccess());
		helper.assertValueEqual(1, scripts.errors().size(), "error count " + scripts.errors());
		LoadError error = scripts.errors().get(0);
		helper.assertValueEqual(id("events/client"), error.file(), "error file");
		helper.assertValueEqual("actions[0]", error.path(), "error path");

		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		scripts.events(Triggers.ENTITY_TICK).fire(pig, 100_000);
		helper.assertValueEqual(5.0f, pig.getHealth(), "good event still runs");
		helper.succeed();
	}
}
