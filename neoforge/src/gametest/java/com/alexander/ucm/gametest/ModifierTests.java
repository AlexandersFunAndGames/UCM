package com.alexander.ucm.gametest;

import com.alexander.ucm.Constants;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Property;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.store.Behavior;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class ModifierTests {
	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	@GameTest(template = "empty")
	public static void timedModifier(GameTestHelper helper) {
		Scripts scripts = Scripts.load(Map.<ResourceLocation, JsonElement>of(id("events/armor"), JsonParser.parseString("""
			{"trigger": "entity_tick", "actions": [{"type": "add_modifier", "of": "$this", "attribute": "generic.armor", "modifier": "ucmgametest:boost",
				"amount": 5, "operation": "add_value", "duration": 1}]}""")), Side.SERVER, helper.getLevel().registryAccess());
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());

		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		double base = zombie.getAttributeValue(Attributes.ARMOR);
		scripts.events(Triggers.ENTITY_TICK).fire(zombie, 100_000);
		scripts.events(Triggers.ENTITY_TICK).fire(zombie, 100_000);
		helper.assertValueEqual(base + 5, zombie.getAttributeValue(Attributes.ARMOR), "armor with the modifier");

		Zombie loaded = EntityType.ZOMBIE.create(helper.getLevel());
		loaded.load(zombie.saveWithoutId(new CompoundTag()));
		zombie.discard();
		helper.assertValueEqual(base + 5, loaded.getAttributeValue(Attributes.ARMOR), "armor after the round trip");
		CompoundTag saved = PlatformHelper.getInstance().dataStore(loaded).save(helper.getLevel().registryAccess());
		helper.assertValueEqual(20, saved.getList("modifiers", Tag.TAG_COMPOUND).getCompound(0).getInt("ticks"),
			"modifier ticks left after the round trip");
		helper.getLevel().addFreshEntity(loaded);

		helper.runAfterDelay(10, () -> helper.assertValueEqual(base + 5, loaded.getAttributeValue(Attributes.ARMOR), "armor halfway through"));
		helper.runAfterDelay(25, () -> {
			helper.assertValueEqual(base, loaded.getAttributeValue(Attributes.ARMOR), "armor after the modifier ran out");
			helper.assertFalse(loaded.getAttribute(Attributes.ARMOR).hasModifier(id("boost")), "modifier is still there");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void nothingNewSendsNothing(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper, "functions/boost", """
			{"params": {"of": "living", "amount": "number"}, "body": [{"type": "add_modifier", "of": "$of", "attribute": "generic.armor",
				"modifier": "ucmgametest:boost", "amount": "$amount", "operation": "add_value"}]}""");
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		AttributeInstance armor = zombie.getAttribute(Attributes.ARMOR);
		scripts.function(id("boost")).invoke(new Ctx(0, 100_000), zombie, 5.0);
		zombie.getAttributes().getAttributesToSync().clear();
		scripts.function(id("boost")).invoke(new Ctx(0, 100_000), zombie, 5.0);
		helper.assertFalse(zombie.getAttributes().getAttributesToSync().contains(armor), "the same modifier was sent again");
		scripts.function(id("boost")).invoke(new Ctx(0, 100_000), zombie, 6.0);
		helper.assertTrue(zombie.getAttributes().getAttributesToSync().contains(armor), "a changed modifier wasn't sent");

		// a state's modifier isn't saved, the block has to make it one that is
		armor.addOrUpdateTransientModifier(new AttributeModifier(id("boost"), 5, AttributeModifier.Operation.ADD_VALUE));
		scripts.function(id("boost")).invoke(new Ctx(0, 100_000), zombie, 5.0);
		helper.assertTrue(zombie.saveWithoutId(new CompoundTag()).getList("attributes", Tag.TAG_COMPOUND).toString().contains("amount:5.0d"), "the modifier isn't saved");

		Behavior.HEIGHT.set(zombie, 3.0);
		var behaviors = PlatformHelper.getInstance().behaviors(zombie);
		Behavior.HEIGHT.set(zombie, 3.0);
		helper.assertTrue(behaviors == PlatformHelper.getInstance().behaviors(zombie), "the same height was set again");
		Behavior.HEIGHT.set(zombie, 4.0);
		helper.assertValueEqual(4F, zombie.getBbHeight(), "changed height");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void attributeValue(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper, "functions/max", """
			{"params": {"of": "living"}, "returns": "number", "value": {"type": "attribute", "of": "$of", "attribute": "generic.max_health"}}""",
			"functions/boost", """
			{"params": {"of": "living"}, "body": [{"type": "add_modifier", "of": "$of", "attribute": "generic.max_health",
				"modifier": "ucmgametest:boost", "amount": 5, "operation": "add_value"}]}""");
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		double base = zombie.getAttributeValue(Attributes.MAX_HEALTH);
		helper.assertValueEqual(base, scripts.function(id("max")).invoke(new Ctx(0, 100_000), zombie), "max health");
		scripts.function(id("boost")).invoke(new Ctx(0, 100_000), zombie);
		helper.assertValueEqual(base + 5, scripts.function(id("max")).invoke(new Ctx(0, 100_000), zombie), "boosted");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void modifierErrors(GameTestHelper helper) {
		Scripts scripts = Scripts.load(Map.<ResourceLocation, JsonElement>of(
			id("events/unknown_attribute"), JsonParser.parseString("""
				{"trigger": "entity_tick", "actions": [{"type": "remove_modifier", "of": "$this", "attribute": "generic.nope", "modifier": "boost"}]}"""),
			id("events/unknown_operation"), JsonParser.parseString("""
				{"trigger": "entity_tick", "actions": [{"type": "add_modifier", "of": "$this", "attribute": "generic.armor", "modifier": "boost",
					"amount": 1, "operation": "times"}]}"""),
			id("events/fine"), JsonParser.parseString("""
				{"trigger": "entity_tick", "actions": [{"type": "set", "property": "no_gravity", "of": "$this",
					"value": {"type": "has_modifier", "of": "$this", "attribute": "minecraft:generic.scale", "modifier": "boost"}}]}""")
		), Side.SERVER, helper.getLevel().registryAccess());
		helper.assertValueEqual(2, scripts.errors().size(), "error count, got " + scripts.errors());
		String errors = scripts.errors().toString();
		helper.assertTrue(errors.contains("unknown attribute 'minecraft:generic.nope'"), "unknown attribute error: " + errors);
		helper.assertTrue(errors.contains("unknown operation 'times'"), "unknown operation error: " + errors);
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void fireImmune(GameTestHelper helper) {
		Property fireImmune = ScriptRegistries.PROPERTIES.get(Constants.id("fire_immune"));
		Zombie immune = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		Zombie plain = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 3, 1, 1);
		helper.assertFalse(fireImmune.getBool(immune), "zombies burn without an override");
		fireImmune.set(immune, true);

		Zombie loaded = EntityType.ZOMBIE.create(helper.getLevel());
		loaded.load(immune.saveWithoutId(new CompoundTag()));
		helper.assertTrue(fireImmune.getBool(loaded), "fire_immune after the round trip");

		immune.lavaHurt();
		plain.lavaHurt();
		helper.assertValueEqual(immune.getMaxHealth(), immune.getHealth(), "fire immune zombie health after lava");
		helper.assertFalse(immune.isOnFire(), "fire immune zombie caught fire");
		helper.assertTrue(plain.getHealth() < plain.getMaxHealth(), "plain zombie wasn't hurt by lava");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void pushable(GameTestHelper helper) {
		Property pushable = ScriptRegistries.PROPERTIES.get(Constants.id("pushable"));
		Zombie stuck = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		Zombie pusher = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		pusher.setPos(stuck.position().add(0.5, 0, 0));
		pushable.set(stuck, false);
		stuck.setDeltaMovement(Vec3.ZERO);
		pusher.setDeltaMovement(Vec3.ZERO);

		stuck.push(pusher);
		helper.assertValueEqual(0.0, stuck.getDeltaMovement().horizontalDistance(), "unpushable zombie motion");
		helper.assertTrue(pusher.getDeltaMovement().horizontalDistance() > 0, "the other zombie wasn't pushed");
		helper.assertFalse(EntitySelector.pushableBy(pusher).test(stuck), "unpushable zombie is picked for pushing");

		ArmorStand stand = helper.spawn(EntityType.ARMOR_STAND, 3, 1, 1);
		helper.assertFalse(EntitySelector.pushableBy(pusher).test(stand), "armor stands can't be pushed without an override");
		pushable.set(stand, true);
		helper.assertTrue(EntitySelector.pushableBy(pusher).test(stand), "pushable armor stand isn't picked for pushing");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void resetPushable(GameTestHelper helper) {
		Scripts scripts = Scripts.load(Map.<ResourceLocation, JsonElement>of(
			id("events/reset"), JsonParser.parseString("""
				{"trigger": "entity_tick", "actions": [{"type": "reset", "property": "pushable", "of": "$this"}]}"""),
			id("events/not_an_override"), JsonParser.parseString("""
				{"trigger": "entity_tick", "actions": [{"type": "reset", "property": "health", "of": "$this"}]}""")
		), Side.SERVER, helper.getLevel().registryAccess());
		helper.assertValueEqual(1, scripts.errors().size(), "error count, got " + scripts.errors());
		helper.assertTrue(scripts.errors().toString().contains("can't be reset"), "reset health error: " + scripts.errors());

		Property pushable = ScriptRegistries.PROPERTIES.get(Constants.id("pushable"));
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		pushable.set(zombie, false);
		helper.assertFalse(pushable.getBool(zombie), "zombie is pushable after setting it false");
		scripts.events(Triggers.ENTITY_TICK).fire(zombie, 100_000);
		helper.assertTrue(pushable.getBool(zombie), "zombie isn't pushable after the reset");
		helper.assertFalse(zombie.saveWithoutId(new CompoundTag()).getCompound("neoforge:attachments").contains("ucm:behaviors"),
			"behaviors still save after the reset");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void casts(GameTestHelper helper) {
		Scripts scripts = Scripts.load(Map.<ResourceLocation, JsonElement>of(id("events/casts"), JsonParser.parseString("""
			{"trigger": "entity_join", "actions": [
				{"type": "set", "property": "no_gravity", "of": "$this", "value": {"type": "exists", "value": {"type": "as_living", "entity": "$this"}}},
				{"type": "set", "property": "fire_immune", "of": "$this",
					"value": {"type": "not", "value": {"type": "exists", "value": {"type": "as_player", "entity": "$this"}}}}
			]}""")), Side.SERVER, helper.getLevel().registryAccess());
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());

		Minecart cart = helper.spawn(EntityType.MINECART, 1, 1, 1);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 3, 1, 1);
		scripts.events(Triggers.ENTITY_JOIN).fire(cart, 100_000);
		scripts.events(Triggers.ENTITY_JOIN).fire(pig, 100_000);
		helper.assertFalse(cart.isNoGravity(), "a minecart counts as living");
		helper.assertTrue(pig.isNoGravity(), "a pig doesn't count as living");
		helper.assertTrue(pig.fireImmune(), "a pig counts as a player");
		helper.succeed();
	}
}
