package com.alexander.ucm.gametest;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.event.EventIndex;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class CombatTriggerTests {
	private static final List<Trigger> COMBAT = List.of(Triggers.ENTITY_HURT, Triggers.ENTITY_ATTACK, Triggers.ENTITY_DEATH, Triggers.TARGET_CHANGE);

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	private static Scripts load(GameTestHelper helper, String... pathsAndJson) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		for (int i = 0; i < pathsAndJson.length; i += 2) {
			files.put(id(pathsAndJson[i]), JsonParser.parseString(pathsAndJson[i + 1]));
		}
		return Scripts.load(files, Side.SERVER, helper.getLevel().registryAccess());
	}

	// installs the events only while run goes, other tests never see them
	private static void with(GameTestHelper helper, Scripts scripts, Runnable run) {
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Map<Trigger, EventIndex> before = new HashMap<>();
		for (Trigger trigger : COMBAT) {
			before.put(trigger, trigger.events());
			trigger.use(scripts.events(trigger));
		}
		try {
			run.run();
		} finally {
			before.forEach(Trigger::use);
		}
	}

	@GameTest(template = "empty")
	public static void hurtAmountAndCancel(GameTestHelper helper) {
		Scripts scripts = load(helper, "events/half", """
			{"trigger": "entity_hurt", "entities": "minecraft:pig", "actions": [{"type": "set_var", "name": "amount", "value": {"type": "divide", "a": "$amount", "b": 2}}]}""",
			"events/no_fall", """
			{"trigger": "entity_hurt", "entities": "minecraft:pig", "actions": [{"type": "if", "condition": {"type": "equals", "a": "$source", "b": "minecraft:fall"}, "then": [{"type": "cancel"}]}]}""");
		Pig hit = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		Pig fell = helper.spawnWithNoFreeWill(EntityType.PIG, 3, 1, 3);
		DamageSources sources = helper.getLevel().damageSources();
		with(helper, scripts, () -> {
			hit.hurt(sources.generic(), 4);
			fell.hurt(sources.fall(), 4);
		});
		helper.assertValueEqual(8.0f, hit.getHealth(), "4 damage halved");
		helper.assertValueEqual(10.0f, fell.getHealth(), "cancelled fall damage");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void killAndVoidIgnoreCancel(GameTestHelper helper) {
		Scripts cancel = load(helper, "events/mark", """
			{"trigger": "entity_hurt", "entities": "minecraft:pig", "priority": 10, "actions": [{"type": "set", "property": "no_gravity", "of": "$this", "value": true}]}""",
			"events/cancel", """
			{"trigger": "entity_hurt", "entities": "minecraft:pig", "priority": 5, "actions": [{"type": "cancel"}]}""");
		Scripts nothing = load(helper, "events/nothing", """
			{"trigger": "entity_hurt", "entities": "minecraft:pig", "actions": [{"type": "set_var", "name": "amount", "value": 0}]}""");
		Pig killed = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		Pig fell = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 1, 2);
		Pig zeroed = helper.spawnWithNoFreeWill(EntityType.PIG, 3, 1, 3);
		Pig safe = helper.spawnWithNoFreeWill(EntityType.PIG, 4, 1, 4);
		DamageSources sources = helper.getLevel().damageSources();
		with(helper, cancel, () -> {
			killed.kill();
			fell.hurt(sources.fellOutOfWorld(), 4);
			safe.hurt(sources.generic(), 4);
		});
		with(helper, nothing, () -> zeroed.kill());
		helper.assertTrue(killed.isDeadOrDying(), "cancel stopped /kill");
		helper.assertTrue(killed.isNoGravity(), "event didn't run for /kill");
		helper.assertValueEqual(6.0f, fell.getHealth(), "void damage through a cancel");
		helper.assertTrue(zeroed.isDeadOrDying(), "a changed amount stopped /kill");
		helper.assertValueEqual(10.0f, safe.getHealth(), "cancelled generic damage");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void attackBonus(GameTestHelper helper) {
		Scripts scripts = load(helper, "events/bonus", """
			{"trigger": "entity_attack", "entities": "minecraft:zombie", "actions": [{"type": "set_var", "name": "amount", "value": {"type": "add", "a": "$amount", "b": 3}}]}""");
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		Pig bitten = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 1, 1);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 3, 1, 3);
		Pig other = helper.spawnWithNoFreeWill(EntityType.PIG, 4, 1, 4);
		zombie.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(4);
		with(helper, scripts, () -> {
			zombie.doHurtTarget(bitten);
			other.hurt(helper.getLevel().damageSources().mobAttack(pig), 2);
		});
		helper.assertValueEqual(3.0f, bitten.getHealth(), "pig health after the zombie's 4 + 3 hit");
		helper.assertValueEqual(8.0f, other.getHealth(), "pig attacker ran the zombie event");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void deathKiller(GameTestHelper helper) {
		Scripts scripts = load(helper, "events/death", """
			{"trigger": "entity_death", "entities": "minecraft:pig", "actions": [
				{"type": "let", "name": "zombie", "value": {"type": "as_living", "entity": "$killer"}},
				{"type": "set", "property": "health", "of": "$zombie", "value": {"type": "subtract", "a": {"type": "get", "property": "health", "of": "$zombie"}, "b": 1}}]}""");
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 1, 1);
		zombie.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(4);
		pig.setHealth(1);
		with(helper, scripts, () -> zombie.doHurtTarget(pig));
		helper.assertTrue(pig.isDeadOrDying(), "pig survived the hit");
		helper.assertValueEqual(19.0f, zombie.getHealth(), "zombie health after one death event");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void targetChange(GameTestHelper helper) {
		Scripts keep = load(helper, "events/keep", """
			{"trigger": "target_change", "entities": "minecraft:zombie", "actions": [{"type": "cancel"}]}""");
		Scripts redirect = load(helper, "events/redirect", """
			{"trigger": "target_change", "entities": "minecraft:zombie", "actions": [
				{"type": "set_var", "name": "new_target", "value": {"type": "get", "property": "target", "of": {"type": "as_mob", "entity": "$new_target"}}}]}""");
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 3, 1, 3);
		Sheep sheep = helper.spawnWithNoFreeWill(EntityType.SHEEP, 4, 1, 4);
		zombie.setTarget(pig);
		with(helper, keep, () -> zombie.setTarget(sheep));
		helper.assertTrue(zombie.getTarget() == pig, "cancelled change still set the target to " + zombie.getTarget());

		sheep.setTarget(pig);
		zombie.setTarget(null);
		with(helper, redirect, () -> zombie.setTarget(sheep));
		helper.assertTrue(zombie.getTarget() == pig, "redirect to the sheep's target gave " + zombie.getTarget());
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void chainOrder(GameTestHelper helper) {
		Scripts scripts = load(helper, "events/bonus", """
			{"trigger": "entity_attack", "entities": "minecraft:zombie", "actions": [{"type": "set_var", "name": "amount", "value": {"type": "add", "a": "$amount", "b": 3}}]}""",
			"events/double", """
			{"trigger": "entity_hurt", "entities": "minecraft:pig", "priority": 10, "actions": [{"type": "set_var", "name": "amount", "value": {"type": "multiply", "a": "$amount", "b": 2}}]}""",
			"events/minus", """
			{"trigger": "entity_hurt", "entities": "minecraft:pig", "priority": 5, "actions": [{"type": "set_var", "name": "amount", "value": {"type": "subtract", "a": "$amount", "b": 1}}]}""");
		Scripts cancel = load(helper, "events/cancel", """
			{"trigger": "entity_hurt", "entities": "minecraft:pig", "priority": 10, "actions": [{"type": "cancel"}]}""",
			"events/after", """
			{"trigger": "entity_hurt", "entities": "minecraft:pig", "priority": 5, "actions": [{"type": "set", "property": "health", "of": "$this", "value": 1}]}""");
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		Pig bitten = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 1, 1);
		Pig safe = helper.spawnWithNoFreeWill(EntityType.PIG, 3, 1, 3);
		zombie.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(1);
		with(helper, scripts, () -> zombie.doHurtTarget(bitten));
		helper.assertValueEqual(3.0f, bitten.getHealth(), "(1 + 3) * 2 - 1 damage");
		with(helper, cancel, () -> safe.hurt(helper.getLevel().damageSources().generic(), 4));
		helper.assertValueEqual(10.0f, safe.getHealth(), "an event after the cancel ran or the damage landed");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void attackCancelSkipsHurt(GameTestHelper helper) {
		Scripts scripts = load(helper, "events/miss", """
			{"trigger": "entity_attack", "entities": "minecraft:zombie", "actions": [{"type": "cancel"}]}""",
			"events/hurt", """
			{"trigger": "entity_hurt", "entities": "minecraft:pig", "actions": [{"type": "set", "property": "health", "of": "$this", "value": 1}]}""");
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 1, 1);
		with(helper, scripts, () -> zombie.doHurtTarget(pig));
		helper.assertValueEqual(10.0f, pig.getHealth(), "hurt ran or the damage landed after the attack was cancelled");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void nanAmount(GameTestHelper helper) {
		Scripts scripts = load(helper, "events/three", """
			{"trigger": "entity_hurt", "entities": "minecraft:pig", "priority": 10, "actions": [{"type": "set_var", "name": "amount", "value": 3}]}""",
			"events/nan", """
			{"trigger": "entity_hurt", "entities": "minecraft:pig", "priority": 5, "actions": [{"type": "set_var", "name": "amount", "value": {"type": "divide", "a": 0, "b": 0}}]}""");
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		with(helper, scripts, () -> pig.hurt(helper.getLevel().damageSources().generic(), 4));
		helper.assertValueEqual(7.0f, pig.getHealth(), "NaN should keep the 3 from the event before");
		helper.assertValueEqual(1, scripts.events(Triggers.ENTITY_HURT).all().get(1).failures(), "NaN event failures");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void skipsHitsThatWontLand(GameTestHelper helper) {
		Scripts scripts = load(helper, "events/float", """
			{"trigger": "entity_hurt", "entities": "minecraft:pig", "actions": [{"type": "set", "property": "no_gravity", "of": "$this", "value": true}]}""");
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		DamageSources sources = helper.getLevel().damageSources();
		pig.hurt(sources.generic(), 4);
		with(helper, scripts, () -> pig.hurt(sources.generic(), 2));
		helper.assertTrue(!pig.isNoGravity(), "event ran for a hit the i-frames ate");
		with(helper, scripts, () -> pig.hurt(sources.generic(), 6));
		helper.assertTrue(pig.isNoGravity(), "event skipped a hit stronger than the last one");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void loadErrors(GameTestHelper helper) {
		Scripts scripts = load(helper, "events/tick_cancel", """
			{"trigger": "entity_tick", "actions": [{"type": "cancel"}]}""",
			"events/death_cancel", """
			{"trigger": "entity_death", "actions": [{"type": "cancel"}]}""",
			"events/set_source", """
			{"trigger": "entity_hurt", "actions": [{"type": "set_var", "name": "source", "value": "minecraft:magic"}]}""",
			"events/set_old", """
			{"trigger": "target_change", "actions": [{"type": "set_var", "name": "old_target", "value": "$new_target"}]}""",
			"events/good", """
			{"trigger": "target_change", "actions": [{"type": "set_var", "name": "new_target", "value": "$old_target"}]}""");
		helper.assertValueEqual(4, scripts.errors().size(), "error count " + scripts.errors());
		for (LoadError error : scripts.errors()) {
			helper.assertTrue(!error.file().equals(id("events/good")), "writable new_target failed: " + error);
			helper.assertValueEqual(error.file().getPath().startsWith("events/set") ? "actions[0].name" : "actions[0]", error.path(), "error path of " + error.file());
		}
		helper.assertTrue(scripts.events(Triggers.TARGET_CHANGE).all().size() == 1, "good event didn't load");
		helper.succeed();
	}
}
