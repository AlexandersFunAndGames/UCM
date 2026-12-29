package com.alexander.ucm.gametest;

import com.alexander.ucm.Constants;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.mixin.MobAccessor;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Property;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.store.Behavior;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class OverrideTests {
	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	private static Object call(Scripts scripts, String function, Object... args) {
		return scripts.function(id(function)).invoke(new Ctx(0, 100_000), args);
	}

	@GameTest(template = "empty")
	public static void sizeOverride(GameTestHelper helper) {
		Scripts scripts = Scripts.load(Map.<ResourceLocation, JsonElement>of(
			id("functions/grow"), JsonParser.parseString("""
				{"params": {"e": "entity"}, "body": [{"type": "set", "property": "height", "of": "$e", "value": 3}]}"""),
			id("functions/shrink"), JsonParser.parseString("""
				{"params": {"e": "entity"}, "body": [{"type": "reset", "property": "height", "of": "$e"}]}"""),
			id("functions/tower"), JsonParser.parseString("""
				{"params": {"e": "entity"}, "body": [{"type": "set", "property": "width", "of": "$e", "value": 100}]}""")
		), Side.SERVER, helper.getLevel().registryAccess());
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());

		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		float height = zombie.getBbHeight(), eye = zombie.getEyeHeight();
		call(scripts, "grow", zombie);
		helper.assertValueEqual(3f, zombie.getBbHeight(), "height with the override");
		helper.assertTrue(Math.abs(zombie.getBoundingBox().getYsize() - 3) < 1e-6, "box height " + zombie.getBoundingBox().getYsize());
		helper.assertTrue(Math.abs(zombie.getEyeHeight() - eye * 3 / height) < 1e-4, "eye height didn't scale: " + zombie.getEyeHeight());

		Zombie loaded = EntityType.ZOMBIE.create(helper.getLevel());
		loaded.load(zombie.saveWithoutId(new CompoundTag()));
		zombie.discard();
		helper.getLevel().addFreshEntity(loaded);
		helper.assertValueEqual(3f, loaded.getBbHeight(), "height after the round trip");
		helper.assertTrue(Math.abs(loaded.getBoundingBox().getYsize() - 3) < 1e-6, "box height after the round trip");

		call(scripts, "shrink", loaded);
		helper.assertValueEqual(height, loaded.getBbHeight(), "height after the reset");
		helper.assertValueEqual(eye, loaded.getEyeHeight(), "eye height after the reset");
		helper.assertTrue(Math.abs(loaded.getBoundingBox().getYsize() - height) < 1e-6, "box height after the reset");
		try {
			call(scripts, "tower", loaded);
			helper.fail("width 100 got past the limit");
		} catch (ScriptException e) {
			helper.assertTrue(e.getMessage().contains("limit"), "width limit error: " + e.getMessage());
		}
		helper.assertFalse(loaded.saveWithoutId(new CompoundTag()).getCompound("neoforge:attachments").contains("ucm:behaviors"),
			"behaviors still save after the reset");
		helper.succeed();
	}

	@GameTest(template = "empty", timeoutTicks = 40)
	public static void convertedZombieKeepsOverrides(GameTestHelper helper) {
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		Behavior.HEIGHT.set(zombie, 3.0);
		Behavior.PUSHABLE.set(zombie, false);
		CompoundTag tag = new CompoundTag();
		tag.putInt("DrownedConversionTime", 0);
		// readAdditionalSaveData clears persistence
		tag.putBoolean("PersistenceRequired", true);
		zombie.readAdditionalSaveData(tag);
		helper.succeedWhen(() -> {
			List<Drowned> drowned = helper.getEntities(EntityType.DROWNED);
			helper.assertValueEqual(1, drowned.size(), "converted zombies");
			helper.assertValueEqual(3f, drowned.getFirst().getBbHeight(), "height after converting");
			helper.assertValueEqual(false, Behavior.PUSHABLE.get(drowned.getFirst()), "pushable after converting");
		});
	}

	@GameTest(template = "empty")
	public static void playerSize(GameTestHelper helper) {
		Property height = ScriptRegistries.PROPERTIES.get(Constants.id("height"));
		// a mock server player's connection rejects the attachment sync
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		float crouchRatio = player.getDimensions(Pose.CROUCHING).height() / player.getDimensions(Pose.STANDING).height();
		height.set(player, 3.0);
		helper.assertTrue(Math.abs(player.getBbHeight() - 3) < 1e-5, "standing height " + player.getBbHeight());
		player.setPose(Pose.CROUCHING);
		helper.assertTrue(Math.abs(player.getBbHeight() - 3 * crouchRatio) < 1e-5, "crouching height " + player.getBbHeight());

		player.getAttribute(Attributes.SCALE).addPermanentModifier(new AttributeModifier(id("double"), 1,
			AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		player.refreshDimensions();
		helper.assertTrue(Math.abs(player.getBbHeight() - 6 * crouchRatio) < 1e-5, "scaled crouching height " + player.getBbHeight());
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void sizeReadBack(GameTestHelper helper) {
		Scripts scripts = Scripts.load(Map.<ResourceLocation, JsonElement>of(
			id("functions/same"), JsonParser.parseString("""
				{"params": {"e": "entity"}, "body": [{"type": "set", "property": "height", "of": "$e",
					"value": {"type": "get", "property": "height", "of": "$e"}}]}""")
		), Side.SERVER, helper.getLevel().registryAccess());
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		zombie.getAttribute(Attributes.SCALE).addPermanentModifier(new AttributeModifier(id("double"), 1,
			AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		zombie.refreshDimensions();
		double box = zombie.getBoundingBox().getYsize();
		call(scripts, "same", zombie);
		helper.assertTrue(Math.abs(zombie.getBoundingBox().getYsize() - box) < 1e-5, "box went from " + box + " to " + zombie.getBoundingBox().getYsize());
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void enumOverride(GameTestHelper helper) {
		Scripts scripts = Scripts.load(Map.<ResourceLocation, JsonElement>of(
			id("functions/ignore"), JsonParser.parseString("""
				{"params": {"e": "entity"}, "body": [{"type": "set", "property": "piston_reaction", "of": "$e", "value": "ignore"}]}"""),
			id("functions/read"), JsonParser.parseString("""
				{"params": {"e": "entity"}, "returns": "string", "result": {"type": "get", "property": "piston_reaction", "of": "$e"}}"""),
			id("functions/computed"), JsonParser.parseString("""
				{"params": {"e": "entity"}, "body": [{"type": "set", "property": "piston_reaction", "of": "$e",
					"value": {"type": "get", "property": "type", "of": "$e"}}]}"""),
			id("functions/player_sounds"), JsonParser.parseString("""
				{"params": {"e": "entity"}, "body": [{"type": "set", "property": "sound_source", "of": "$e", "value": "player"}]}"""),
			id("functions/read_sounds"), JsonParser.parseString("""
				{"params": {"e": "entity"}, "returns": "string", "result": {"type": "get", "property": "sound_source", "of": "$e"}}"""),
			id("functions/sideways"), JsonParser.parseString("""
				{"params": {"e": "entity"}, "body": [{"type": "set", "property": "piston_reaction", "of": "$e", "value": "sideways"}]}""")
		), Side.SERVER, helper.getLevel().registryAccess());
		helper.assertValueEqual(1, scripts.errors().size(), "error count, got " + scripts.errors());
		helper.assertTrue(scripts.errors().toString().contains("sideways"), "unknown literal error: " + scripts.errors());

		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		helper.assertValueEqual("normal", call(scripts, "read", zombie), "vanilla piston reaction");
		call(scripts, "ignore", zombie);
		helper.assertValueEqual("ignore", call(scripts, "read", zombie), "piston reaction read back");
		helper.assertValueEqual(PushReaction.IGNORE, zombie.getPistonPushReaction(), "zombie piston reaction");

		ArmorStand stand = helper.spawn(EntityType.ARMOR_STAND, 3, 1, 1);
		call(scripts, "ignore", stand);
		helper.assertValueEqual(PushReaction.IGNORE, stand.getPistonPushReaction(), "armor stand piston reaction");

		try {
			call(scripts, "computed", zombie);
			helper.fail("a computed unknown name didn't throw");
		} catch (ScriptException e) {
			helper.assertTrue(e.getMessage().contains("minecraft:zombie"), "computed name error: " + e.getMessage());
		}

		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 5, 1, 1);
		helper.assertValueEqual("neutral", call(scripts, "read_sounds", pig), "vanilla pig sound source");
		call(scripts, "player_sounds", pig);
		helper.assertValueEqual(SoundSource.PLAYERS, pig.getSoundSource(), "pig sound source");
		helper.assertValueEqual("player", call(scripts, "read_sounds", pig), "pig sound source read back");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void experienceReward(GameTestHelper helper) {
		Property reward = ScriptRegistries.PROPERTIES.get(Constants.id("experience_reward"));
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		reward.set(zombie, 0.0);
		zombie.hurt(zombie.damageSources().playerAttack(player), 1000);
		helper.assertTrue(zombie.isDeadOrDying(), "zombie survived");
		helper.assertTrue(helper.getEntities(EntityType.EXPERIENCE_ORB).isEmpty(), "zombie with no reward dropped xp");

		Zombie control = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 3, 1, 1);
		control.hurt(control.damageSources().playerAttack(player), 1000);
		int dropped = helper.getEntities(EntityType.EXPERIENCE_ORB).stream().mapToInt(ExperienceOrb::getValue).sum();
		helper.assertTrue(dropped > 0, "plain zombie dropped no xp");
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void experienceRewardRead(GameTestHelper helper) {
		Property reward = ScriptRegistries.PROPERTIES.get(Constants.id("experience_reward"));
		Zombie baby = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		baby.setBaby(true);
		int before = ((MobAccessor) baby).ucm$getXpReward();
		double first = reward.getNumber(baby);
		reward.getNumber(baby);
		reward.getNumber(baby);
		helper.assertValueEqual(first, reward.getNumber(baby), "reward read");
		helper.assertValueEqual(before, ((MobAccessor) baby).ucm$getXpReward(), "xpReward after reading it");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void deathDuration(GameTestHelper helper) {
		Property duration = ScriptRegistries.PROPERTIES.get(Constants.id("death_duration"));
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		Zombie control = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 3, 1, 1);
		duration.set(zombie, 40.0);
		zombie.kill();
		control.kill();
		helper.runAfterDelay(25, () -> {
			helper.assertTrue(control.isRemoved(), "plain zombie is still around after 25 ticks");
			helper.assertFalse(zombie.isRemoved(), "zombie with a 40 tick death is gone after 25 ticks");
		});
		helper.runAfterDelay(45, () -> {
			helper.assertTrue(zombie.isRemoved(), "zombie with a 40 tick death is still around after 45 ticks");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void oldSavedBehaviors(GameTestHelper helper) {
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		CompoundTag tag = zombie.saveWithoutId(new CompoundTag());
		zombie.discard();
		CompoundTag behaviors = new CompoundTag();
		behaviors.put("pushable", ByteTag.valueOf(false));
		behaviors.put("fire_immune", ByteTag.valueOf(true));
		behaviors.put("scale", DoubleTag.valueOf(2));
		CompoundTag attachments = new CompoundTag();
		attachments.put("ucm:behaviors", behaviors);
		tag.put("neoforge:attachments", attachments);

		Zombie loaded = EntityType.ZOMBIE.create(helper.getLevel());
		loaded.load(tag);
		Property pushable = ScriptRegistries.PROPERTIES.get(Constants.id("pushable"));
		helper.assertFalse(pushable.getBool(loaded), "pushable from the old save");
		helper.assertTrue(loaded.fireImmune(), "fire_immune from the old save");
		CompoundTag saved = loaded.saveWithoutId(new CompoundTag()).getCompound("neoforge:attachments").getCompound("ucm:behaviors");
		helper.assertValueEqual(2, saved.size(), "saved overrides, got " + saved);
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void overriddenMethods(GameTestHelper helper) {
		Property pickable = ScriptRegistries.PROPERTIES.get(Constants.id("pickable"));
		Property solid = ScriptRegistries.PROPERTIES.get(Constants.id("solid"));
		ArmorStand stand = helper.spawn(EntityType.ARMOR_STAND, 1, 1, 1);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 4, 1, 1);
		helper.assertTrue(stand.isPickable() && !pig.canBeCollidedWith(), "vanilla pickable and solid");

		pickable.set(stand, false);
		solid.set(pig, true);
		helper.assertFalse(stand.isPickable(), "armor stand still pickable");
		helper.assertFalse(pickable.getBool(stand), "pickable read back");
		helper.assertTrue(pig.canBeCollidedWith(), "pig isn't solid");
		helper.assertTrue(solid.getBool(pig), "solid read back");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void immobile(GameTestHelper helper) {
		floor(helper);
		Property immobile = ScriptRegistries.PROPERTIES.get(Constants.id("immobile"));
		Pig frozen = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		Pig control = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 5);
		immobile.set(frozen, true);
		Vec3 start = frozen.position(), controlStart = control.position();
		BlockPos goal = helper.absolutePos(new BlockPos(7, 1, 1)), controlGoal = helper.absolutePos(new BlockPos(7, 1, 5));
		// ground navigation won't path until the pigs have landed
		helper.runAfterDelay(5, () -> {
			frozen.getNavigation().moveTo(goal.getX() + 0.5, goal.getY(), goal.getZ() + 0.5, 1);
			control.getNavigation().moveTo(controlGoal.getX() + 0.5, controlGoal.getY(), controlGoal.getZ() + 0.5, 1);
		});
		helper.runAfterDelay(45, () -> {
			helper.assertTrue(control.position().x - controlStart.x > 1, "plain pig didn't walk, moved " + (control.position().x - controlStart.x));
			helper.assertTrue(frozen.position().distanceTo(start) < 0.1, "immobile pig moved " + frozen.position().distanceTo(start));
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void maxAir(GameTestHelper helper) {
		floor(helper);
		Property maxAir = ScriptRegistries.PROPERTIES.get(Constants.id("max_air"));
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		maxAir.set(pig, 100.0);
		pig.setAirSupply(0);
		helper.runAfterDelay(40, () -> {
			helper.assertValueEqual(100, pig.getAirSupply(), "air after refilling out of water");
			helper.assertValueEqual(100.0, maxAir.getNumber(pig), "max_air read back");
			helper.succeed();
		});
	}

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 9; x++) {
			for (int z = 0; z < 9; z++) helper.setBlock(x, 0, z, Blocks.STONE);
		}
	}
}
