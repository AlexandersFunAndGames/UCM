package com.alexander.ucm.gametest;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.state.StateFile;
import com.alexander.ucm.state.States;
import com.alexander.ucm.store.DataKey;
import com.alexander.ucm.store.DataStore;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

// the pack's rage lasts 20 ticks, adds 4 attack damage and logs what ran
@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class StateTests {
	private static final ResourceLocation RAGE = ResourceLocation.parse("ucmgametest:rage");

	private static Scripts blocks(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper, "states/rage", "{}",
			"functions/start", """
				{"params": {"e": "entity"}, "body": [{"type": "start_state", "on": "$e", "state": "rage"}]}""",
			"functions/stop", """
				{"params": {"e": "entity"}, "body": [{"type": "stop_state", "on": "$e", "state": "rage"}]}""",
			"functions/has", """
				{"params": {"e": "entity"}, "returns": "boolean", "result": {"type": "has_state", "on": "$e", "state": "rage"}}""",
			"functions/left", """
				{"params": {"e": "entity"}, "returns": "number", "result": {"type": "state_time_left", "on": "$e", "state": "rage"}}""");
		helper.assertTrue(scripts.errors().isEmpty(), "the state blocks didn't compile: " + scripts.errors());
		return scripts;
	}

	private static Object run(Scripts scripts, String function, Entity entity) {
		return scripts.function(ResourceLocation.parse("ucmgametest:" + function)).invoke(new Ctx(0, 100_000), entity);
	}

	private static String log(Entity entity) {
		DataStore.Entry entry = PlatformHelper.getInstance().dataStore(entity).get(DataKey.active(ResourceLocation.parse("ucmgametest:state_log")));
		return entry == null ? "" : entry.value().toString();
	}

	@GameTest(template = "empty")
	public static void stateFilesLoadOrSayWhy(GameTestHelper helper) {
		String modifier = "{\"attribute\": \"generic.armor\", \"amount\": 1, \"operation\": \"add_value\"}";
		Scripts scripts = MoveTests.load(helper, "effects/aura", "{\"layers\": [{\"type\": \"sound\", \"sound\": \"a\", \"loop\": true}]}",
			"states/empty", "{}",
			"states/full", """
				{"length": 20, "effects": ["aura"], "keep_on_death": true, "modifiers": [
					{"attribute": "minecraft:generic.movement_speed", "amount": 0.2, "operation": "add_multiplied_base"}],
					"on_start": [{"type": "start_state", "state": "empty"}], "on_tick": [], "on_end": [{"type": "if", "condition": "$expired", "then": []}]}""",
			"states/key", "{\"lenght\": 1}",
			"states/length", "{\"length\": 0}",
			"states/effect", "{\"effects\": [\"aura\", \"nope\"]}",
			"states/attribute", "{\"modifiers\": [{\"attribute\": \"nope\", \"amount\": 1, \"operation\": \"add_value\"}]}",
			"states/prevents", "{\"prevents\": [\"attack\", \"sneeze\"]}",
			"states/many", "{\"modifiers\": [" + (modifier + ",").repeat(16) + modifier + "]}",
			"states/unknown", "{\"on_tick\": [{\"type\": \"start_state\", \"state\": \"nope\"}]}",
			"attacks/typo", "{\"can_start\": {\"type\": \"has_state\", \"state\": \"nope\"}, \"start\": []}",
			"events/typo", "{\"trigger\": \"state_end\", \"key\": \"nope\", \"actions\": []}");
		Map<String, String> errors = new HashMap<>();
		scripts.errors().forEach(error -> errors.put(error.file().getPath(), error.path()));
		Map<String, String> wanted = Map.of("states/key", "lenght", "states/length", "length", "states/effect", "effects[1]",
			"states/attribute", "modifiers[0].attribute", "states/many", "modifiers", "states/unknown", "on_tick[0].state",
			"attacks/typo", "can_start.state", "events/typo", "key", "states/prevents", "prevents[1]");
		helper.assertValueEqual(wanted, errors, "files with errors");
		helper.assertValueEqual(Set.of(ResourceLocation.parse("ucmgametest:empty"), ResourceLocation.parse("ucmgametest:full")),
			scripts.states().keySet(), "loaded states");
		StateFile full = scripts.states().get(ResourceLocation.parse("ucmgametest:full"));
		helper.assertValueEqual(400, full.length(), "length in ticks");
		helper.assertValueEqual(List.of(ResourceLocation.parse("ucmgametest:aura")), full.effects(), "effects");
		helper.assertValueEqual(true, full.keepOnDeath(), "keep_on_death");
		helper.assertValueEqual(-1, scripts.states().get(ResourceLocation.parse("ucmgametest:empty")).length(), "length when it has none");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void stateRunsAndEnds(GameTestHelper helper) {
		Scripts scripts = blocks(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		double base = zombie.getAttributeValue(Attributes.ATTACK_DAMAGE);
		run(scripts, "start", zombie);
		helper.assertValueEqual(true, run(scripts, "has", zombie), "has_state after start_state");
		helper.assertValueEqual(base + 4, zombie.getAttributeValue(Attributes.ATTACK_DAMAGE), "attack damage in the state");
		helper.assertValueEqual("start started ", log(zombie), "what ran at the start");
		Zombie quitter = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 2, 1, 1);
		States.start(quitter, Scripts.current().states().get(ResourceLocation.parse("ucmgametest:quit")), -1);
		helper.assertValueEqual("start end ", log(quitter), "a state stopped by its own on_start");
		helper.runAfterDelay(25, () -> {
			helper.assertValueEqual(false, run(scripts, "has", zombie), "has_state after a second");
			helper.assertValueEqual(0.0, run(scripts, "left", zombie), "time left after a second");
			helper.assertValueEqual(base, zombie.getAttributeValue(Attributes.ATTACK_DAMAGE), "attack damage after the state");
			helper.assertValueEqual("start started end:true ended:true ", log(zombie), "what ran until it expired");
			helper.assertValueEqual(20.0, GoalTests.count(zombie, "state_ticks"), "on_tick runs");
			run(scripts, "start", zombie);
		});
		helper.runAfterDelay(35, () -> {
			helper.assertTrue((double) run(scripts, "left", zombie) < 0.6, "the time didn't count down");
			run(scripts, "start", zombie);
			helper.assertValueEqual(1.0, run(scripts, "left", zombie), "time left after starting it again");
			helper.assertValueEqual(base + 4, zombie.getAttributeValue(Attributes.ATTACK_DAMAGE), "attack damage after starting it again");
			run(scripts, "stop", zombie);
			helper.assertValueEqual(base, zombie.getAttributeValue(Attributes.ATTACK_DAMAGE), "attack damage after stop_state");
			helper.assertValueEqual("start started end:true ended:true start started end:false ended:false ", log(zombie), "what ran in the end");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void endlessStateIsSentOnce(GameTestHelper helper) {
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		StateFile rage = Scripts.current().states().get(RAGE);
		States.start(zombie, rage, -1);
		States sent = PlatformHelper.getInstance().states(zombie);
		States.start(zombie, rage, -1);
		helper.assertTrue(sent == PlatformHelper.getInstance().states(zombie), "an endless state was sent again");
		States.start(zombie, rage, 10);
		helper.assertValueEqual(10, PlatformHelper.getInstance().states(zombie).on().get(RAGE).ticks(), "ticks after a timed start");
		States.start(zombie, rage, -1);
		helper.assertValueEqual(-1, PlatformHelper.getInstance().states(zombie).on().get(RAGE).ticks(), "ticks after an endless start");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void stateSurvivesSaveAndPrunes(GameTestHelper helper) {
		Scripts scripts = blocks(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		double base = zombie.getAttributeValue(Attributes.ATTACK_DAMAGE);
		run(scripts, "start", zombie);
		helper.runAfterDelay(5, () -> {
			CompoundTag saved = zombie.saveWithoutId(new CompoundTag());
			zombie.discard();
			helper.assertTrue(!saved.getList("attributes", Tag.TAG_COMPOUND).toString().contains("rage"), "the modifier was saved");
			Zombie loaded = EntityType.ZOMBIE.create(helper.getLevel());
			loaded.load(saved);
			helper.assertValueEqual(run(scripts, "left", zombie), run(scripts, "left", loaded), "time left after loading");
			loaded.load(saved);
			helper.assertValueEqual(base + 4, loaded.getAttributeValue(Attributes.ATTACK_DAMAGE), "attack damage after loading twice");

			CompoundTag states = saved.getCompound("neoforge:attachments").getCompound("ucm:states");
			states.put("ucmgametest:gone", states.get(RAGE.toString()));
			states.remove(RAGE.toString());
			Zombie pruned = EntityType.ZOMBIE.create(helper.getLevel());
			pruned.load(saved);
			helper.assertValueEqual(Map.of(), PlatformHelper.getInstance().states(pruned).on(), "states without their file");
			helper.assertValueEqual(base, pruned.getAttributeValue(Attributes.ATTACK_DAMAGE), "attack damage without the file");
			helper.assertValueEqual("start started ", log(pruned), "what ran without the file");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void stateOnlyAttack(GameTestHelper helper) {
		ServerPlayer player = AttackFileTests.player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.RABBIT_HIDE));
		AttackFileTests.request(player, "rage_only", 1);
		AttackFileTests.steps(helper, player, Map.of(3, () -> {
			helper.assertValueEqual(List.of(1), AttackFileTests.refused(player), "refused without the state");
			Scripts scripts = blocks(helper);
			run(scripts, "start", player);
			AttackFileTests.request(player, "rage_only", 2);
			run(scripts, "stop", player);
			helper.assertValueEqual("[attack.poke 2]", AttackFileTests.playing(player), "playing in the state");
		}));
	}

	@GameTest(template = "empty")
	public static void statesPreventAttacksAndItemUse(GameTestHelper helper) {
		StateFile calm = Scripts.current().states().get(ResourceLocation.parse("ucmgametest:calm"));
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 1, 1);
		IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3, 1, 3);
		zombie.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
		zombie.startUsingItem(InteractionHand.OFF_HAND);
		ServerPlayer player = AttackFileTests.player(helper);
		AttackFileTests.request(player, "slash_1", 1);
		helper.assertValueEqual("[attack.slash 1]", AttackFileTests.playing(player), "playing before the state");
		for (LivingEntity entity : List.of(zombie, golem, player)) States.start(entity, calm, -1);
		helper.assertValueEqual("[]", AttackFileTests.playing(player), "playing in the state");
		helper.assertValueEqual(List.of(1), AttackFileTests.refused(player), "attacks the client was told to stop");

		helper.assertTrue(!zombie.doHurtTarget(pig) && !golem.doHurtTarget(pig), "a mob hit something");
		helper.assertValueEqual(pig.getMaxHealth(), pig.getHealth(), "pig health after the mobs' attacks");
		Scripts scripts = MoveTests.load(helper, "functions/bite", """
			{"params": {"m": "mob", "e": "living"}, "body": [{"type": "melee_attack", "attacker": "$m", "target": "$e"}]}""");
		scripts.function(ResourceLocation.parse("ucmgametest:bite")).invoke(new Ctx(0, 100_000), zombie, pig);
		helper.assertTrue(pig.getHealth() < pig.getMaxHealth(), "a script's attack did nothing");
		float left = pig.getHealth();
		pig.invulnerableTime = 0;
		// the blaze rod has attacks of its own that replace the click
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
		player.attack(pig);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BLAZE_ROD));
		helper.assertValueEqual(left, pig.getHealth(), "pig health after a player's click");

		player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SNOWBALL));
		player.gameMode.useItem(player, helper.getLevel(), player.getOffhandItem(), InteractionHand.OFF_HAND);
		helper.assertValueEqual(0, snowballs(player), "snowballs thrown in the state");
		AttackFileTests.steps(helper, player, Map.of(2, () -> {
			helper.assertTrue(!zombie.isUsingItem(), "the shield is still up");
			zombie.startUsingItem(InteractionHand.OFF_HAND);
			helper.assertTrue(!zombie.isUsingItem(), "the shield came up again");
			AttackFileTests.request(player, "slash_1", 2);
		}, 6, () -> {
			helper.assertValueEqual(List.of(1, 2), AttackFileTests.refused(player), "refused in the state");
			States.stop(player, calm.id());
			player.gameMode.useItem(player, helper.getLevel(), player.getOffhandItem(), InteractionHand.OFF_HAND);
			helper.assertValueEqual(1, snowballs(player), "snowballs thrown after the state");
		}));
	}

	private static int snowballs(ServerPlayer player) {
		return player.level().getEntitiesOfClass(Snowball.class, player.getBoundingBox().inflate(4), ball -> ball.getOwner() == player).size();
	}
}
