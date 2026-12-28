package com.alexander.ucm.gametest;

import com.alexander.ucm.ai.Activities;
import com.alexander.ucm.ai.AiMob;
import com.alexander.ucm.ai.ScriptBehavior;
import com.alexander.ucm.data.ScriptReloadListener;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.mixin.BrainAccessor;
import com.alexander.ucm.script.Side;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class ActivityTests {
	private static final Activity BERSERK = Activities.of(ResourceLocation.fromNamespaceAndPath("example", "berserk"));

	private static Scripts load(GameTestHelper helper, String... pathsAndJson) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		for (int i = 0; i < pathsAndJson.length; i += 2) {
			files.put(ResourceLocation.fromNamespaceAndPath("ucmgametest", pathsAndJson[i]), JsonParser.parseString(pathsAndJson[i + 1]));
		}
		return Scripts.load(files, Side.SERVER, helper.getLevel().registryAccess());
	}

	private static String piglinEdit(String activities) {
		return """
			{"entities": "minecraft:piglin", "brain": {"activities": %s}}""".formatted(activities);
	}

	private static <T extends Mob> T spawn(GameTestHelper helper, EntityType<T> type, int x, Scripts scripts) {
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		T mob = helper.spawn(type, x, 1, 1);
		ScriptReloadListener.detach(mob);
		ScriptReloadListener.attach(mob, scripts);
		return mob;
	}

	@GameTest(template = "empty")
	public static void removedActivity(GameTestHelper helper) {
		Piglin edited = spawn(helper, EntityType.PIGLIN, 1, load(helper, "ai/piglin", piglinEdit("{\"minecraft:fight\": {\"remove\": true}}")));
		Piglin control = helper.spawn(EntityType.PIGLIN, 4, 1, 1);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 1, 4);
		edited.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, pig);
		control.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, pig);
		boolean[] controlFought = {false};
		helper.startSequence()
			.thenExecuteFor(10, () -> {
				helper.assertFalse(edited.getBrain().isActive(Activity.FIGHT), "fight active with it removed");
				controlFought[0] |= control.getBrain().isActive(Activity.FIGHT);
			})
			.thenExecute(() -> {
				helper.assertTrue(controlFought[0], "control piglin never fought");
				helper.assertTrue(edited.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET), "attack_target gone");
			})
			.thenSucceed();
	}

	@GameTest(template = "empty")
	public static void reorderedActivity(GameTestHelper helper) {
		Piglin edited = spawn(helper, EntityType.PIGLIN, 1, load(helper, "ai/piglin", piglinEdit("{\"avoid\": {\"before\": \"minecraft:fight\"}}")));
		Piglin control = helper.spawn(EntityType.PIGLIN, 4, 1, 1);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 1, 4);
		for (Piglin piglin : List.of(edited, control)) {
			piglin.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, pig);
			piglin.getBrain().setMemory(MemoryModuleType.AVOID_TARGET, pig);
		}
		boolean[] avoided = {false};
		boolean[] controlFought = {false};
		helper.startSequence()
			.thenExecuteFor(10, () -> {
				helper.assertFalse(edited.getBrain().isActive(Activity.FIGHT), "fight picked over avoid");
				avoided[0] |= edited.getBrain().isActive(Activity.AVOID);
				controlFought[0] |= control.getBrain().isActive(Activity.FIGHT);
			})
			.thenExecute(() -> {
				helper.assertTrue(avoided[0], "edited piglin never avoided");
				helper.assertTrue(controlFought[0], "control piglin never fought");
			})
			.thenSucceed();
	}

	@GameTest(template = "empty")
	public static void editedRequirements(GameTestHelper helper) {
		Piglin piglin = spawn(helper, EntityType.PIGLIN, 1, load(helper, "ai/piglin", piglinEdit("""
			{"minecraft:fight": {"requires": {"minecraft:attack_target": "present", "admiring_disabled": "absent"}}}""")));
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 1, 4);
		piglin.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, pig);
		piglin.getBrain().setMemory(MemoryModuleType.ADMIRING_DISABLED, true);
		helper.startSequence()
			.thenExecuteFor(10, () -> helper.assertFalse(piglin.getBrain().isActive(Activity.FIGHT), "fight active with admiring_disabled set"))
			.thenExecute(() -> {
				piglin.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, pig);
				piglin.getBrain().eraseMemory(MemoryModuleType.ADMIRING_DISABLED);
			})
			.thenWaitUntil(() -> helper.assertTrue(piglin.getBrain().isActive(Activity.FIGHT), "fight not active after erasing admiring_disabled"))
			.thenSucceed();
	}

	@GameTest(template = "empty")
	public static void newActivity(GameTestHelper helper) {
		Piglin piglin = spawn(helper, EntityType.PIGLIN, 1, load(helper, "ai/piglin", piglinEdit("""
			{"example:berserk": {"after": "minecraft:admire_item", "requires": {"minecraft:attack_target": "present"}}}""")));
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 1, 4);
		piglin.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, pig);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(piglin.getBrain().isActive(BERSERK), "berserk not active"))
			.thenExecute(() -> {
				helper.assertFalse(piglin.getBrain().isActive(Activity.FIGHT), "fight active next to berserk");
				piglin.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
			})
			.thenWaitUntil(() -> helper.assertFalse(piglin.getBrain().isActive(BERSERK), "berserk still active without attack_target"))
			.thenSucceed();
	}

	@GameTest(template = "empty", timeoutTicks = 150)
	public static void villagerPanicRemoved(GameTestHelper helper) {
		Villager edited = spawn(helper, EntityType.VILLAGER, 1, load(helper, "ai/villager", """
			{"entities": "minecraft:villager", "brain": {"activities": {"panic": {"remove": true}}}}"""));
		Villager control = helper.spawn(EntityType.VILLAGER, 4, 1, 1);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 2, 1, 4);
		boolean[] controlPanicked = {false};
		helper.startSequence()
			.thenExecuteFor(40, () -> {
				for (Villager villager : List.of(edited, control)) {
					villager.getBrain().setMemory(MemoryModuleType.HURT_BY, helper.getLevel().damageSources().mobAttack(zombie));
					villager.getBrain().setMemory(MemoryModuleType.HURT_BY_ENTITY, zombie);
				}
				helper.assertFalse(edited.getBrain().isActive(Activity.PANIC), "villager panicked with panic removed");
				controlPanicked[0] |= control.getBrain().isActive(Activity.PANIC);
			})
			.thenExecute(() -> {
				helper.assertTrue(controlPanicked[0], "control villager never panicked");
				edited.refreshBrain(helper.getLevel());
			})
			.thenExecuteFor(40, () -> {
				edited.getBrain().setMemory(MemoryModuleType.HURT_BY, helper.getLevel().damageSources().mobAttack(zombie));
				edited.getBrain().setMemory(MemoryModuleType.HURT_BY_ENTITY, zombie);
				helper.assertFalse(edited.getBrain().isActive(Activity.PANIC), "villager panicked after refreshBrain");
			})
			.thenSucceed();
	}

	@GameTest(template = "empty")
	public static void reloadRestoresActivity(GameTestHelper helper) {
		Piglin piglin = spawn(helper, EntityType.PIGLIN, 1, load(helper, "ai/piglin", piglinEdit("{\"minecraft:fight\": {\"remove\": true}}")));
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 1, 4);
		piglin.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, pig);
		helper.startSequence()
			.thenExecuteFor(10, () -> helper.assertFalse(piglin.getBrain().isActive(Activity.FIGHT), "fight active with it removed"))
			.thenExecute(() -> {
				ScriptReloadListener.detach(piglin);
				ScriptReloadListener.attach(piglin, load(helper));
				piglin.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, pig);
			})
			.thenWaitUntil(() -> helper.assertTrue(piglin.getBrain().isActive(Activity.FIGHT), "fight not back after the reload"))
			.thenSucceed();
	}

	@GameTest(template = "empty")
	public static void activityErrors(GameTestHelper helper) {
		Scripts scripts = load(helper,
			"ai/memory", piglinEdit("{\"fight\": {\"requires\": {\"minecraft:not_a_memory\": \"present\"}}}"),
			"ai/status", piglinEdit("{\"fight\": {\"requires\": {\"minecraft:attack_target\": \"here\"}}}"),
			"ai/no_anchor", piglinEdit("{\"example:berserk\": {\"requires\": {\"minecraft:attack_target\": \"present\"}}}"),
			"ai/both", piglinEdit("{\"example:berserk\": {\"before\": \"fight\", \"after\": \"idle\"}}"),
			"ai/remove_and_move", piglinEdit("{\"minecraft:fight\": {\"remove\": true, \"before\": \"idle\"}}"));
		List<String> errors = scripts.errors().stream().map(e -> e.file().getPath() + " " + e.path()).sorted().toList();
		helper.assertValueEqual(List.of(
			"ai/both brain.activities.example:berserk",
			"ai/memory brain.activities.fight.requires.minecraft:not_a_memory",
			"ai/no_anchor brain.activities.example:berserk",
			"ai/remove_and_move brain.activities.minecraft:fight.remove",
			"ai/status brain.activities.fight.requires.minecraft:attack_target"), errors, "errors " + scripts.errors());
		helper.assertTrue(scripts.ai(EntityType.PIGLIN).isEmpty(), "a broken ai file still loaded");
		helper.succeed();
	}

	private static Scripts brainScripts(GameTestHelper helper, String... pathsAndJson) {
		List<String> files = new ArrayList<>(List.of(pathsAndJson));
		for (String key : List.of("goal_starts", "goal_ticks", "goal_stops")) {
			files.add("data/" + key);
			files.add("{\"type\": \"number\"}");
		}
		return load(helper, files.toArray(String[]::new));
	}

	private static String brainGoal(String entity, String activity, String canStart) {
		return """
			{"entities": "%s", "selector": "brain", "activity": "%s", "priority": 0, "can_start": %s, "tick": [%s], "stop": [%s]}"""
			.formatted(entity, activity, canStart, GoalTests.counter("goal_ticks"), GoalTests.counter("goal_stops"));
	}

	private static long ours(Mob mob) {
		return ((BrainAccessor) mob.getBrain()).ucm$behaviors().values().stream()
			.flatMap(activities -> activities.values().stream()).flatMap(Set::stream).filter(behavior -> behavior instanceof ScriptBehavior).count();
	}

	@GameTest(template = "empty")
	public static void behaviorInNewActivity(GameTestHelper helper) {
		Piglin piglin = spawn(helper, EntityType.PIGLIN, 1, brainScripts(helper,
			"ai/piglin",
				piglinEdit("{\"example:berserk\": {\"after\": \"minecraft:admire_item\", \"requires\": {\"minecraft:attack_target\": \"present\"}}}"),
			"goals/berserk", brainGoal("minecraft:piglin", "example:berserk", "{\"type\": \"exists\", \"value\": \"$target\"}")));
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 1, 4);
		piglin.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, pig);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(piglin.getBrain().isActive(BERSERK) && GoalTests.count(piglin, "goal_ticks") > 0,
				"no ticks while berserk"))
			.thenExecute(() -> {
				helper.assertValueEqual(0.0, GoalTests.count(piglin, "goal_stops"), "stops while berserk");
				piglin.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
			})
			.thenWaitUntil(() -> helper.assertValueEqual(1.0, GoalTests.count(piglin, "goal_stops"), "stops after attack_target is gone"))
			.thenExecute(() -> helper.assertValueEqual(BERSERK, ((AiMob) piglin).ucm$brainBehaviors().get(0).goal().inactiveActivity(),
				"inactive activity"))
			.thenSucceed();
	}

	@GameTest(template = "empty")
	public static void behaviorSurvivesNewBrain(GameTestHelper helper) {
		String goal = brainGoal("minecraft:villager", "minecraft:core", "true");
		Villager villager = spawn(helper, EntityType.VILLAGER, 1, brainScripts(helper, "goals/core", goal));
		// the reloaded goal counts goal_starts, a stale behavior would keep raising goal_ticks
		Scripts reloaded = brainScripts(helper, "goals/core", goal.replace("\"key\": \"goal_ticks\"", "\"key\": \"goal_starts\""));
		double[] ticks = {0};
		double[] stops = {0};
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(GoalTests.count(villager, "goal_ticks") > 0, "never ticked"))
			.thenExecute(() -> {
				villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.FARMER));
				villager.refreshBrain(helper.getLevel());
			})
			.thenExecuteAfter(2, () -> {
				helper.assertValueEqual(1L, ours(villager), "behaviors after refreshBrain");
				ticks[0] = GoalTests.count(villager, "goal_ticks");
			})
			.thenWaitUntil(() -> helper.assertTrue(GoalTests.count(villager, "goal_ticks") > ticks[0], "stopped ticking after refreshBrain"))
			.thenExecute(() -> {
				// a jobless farmer resetting its profession rebuilds the brain again, count from here
				stops[0] = GoalTests.count(villager, "goal_stops") + 1;
				ScriptReloadListener.detach(villager);
				ScriptReloadListener.attach(villager, reloaded);
				helper.assertValueEqual(1L, ours(villager), "behaviors after reload");
				helper.assertValueEqual(stops[0], GoalTests.count(villager, "goal_stops"), "stops after reload");
				ticks[0] = GoalTests.count(villager, "goal_ticks");
			})
			.thenWaitUntil(() -> helper.assertTrue(GoalTests.count(villager, "goal_starts") > 0, "reloaded behavior never ticked"))
			.thenExecuteFor(5, () -> {
				helper.assertValueEqual(ticks[0], GoalTests.count(villager, "goal_ticks"), "old behavior ticked after reload");
				helper.assertValueEqual(stops[0], GoalTests.count(villager, "goal_stops"), "stops after reload settled");
			})
			.thenSucceed();
	}

	@GameTest(template = "empty")
	public static void pausedBehavior(GameTestHelper helper) {
		Villager villager = spawn(helper, EntityType.VILLAGER, 1, brainScripts(helper,
			"goals/core", brainGoal("minecraft:villager", "minecraft:core", "true"),
			"goals/pause", """
				{"entities": "minecraft:villager", "priority": 0, "pause_brain": true, "cooldown": 1000,
				"can_start": {"type": "greater", "a": {"type": "data", "key": "goal_ticks", "of": "$this"}, "b": 3},
				"phases": [{"name": "hold", "duration": 2}]}"""));
		double[] ticks = {0};
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertValueEqual(1, ((AiMob) villager).ucm$brainPauses(), "pause goal never started"))
			.thenExecute(() -> {
				helper.assertValueEqual(1.0, GoalTests.count(villager, "goal_stops"), "stops once paused");
				ticks[0] = GoalTests.count(villager, "goal_ticks");
			})
			.thenExecuteFor(10, () -> {
				helper.assertValueEqual(1, ((AiMob) villager).ucm$brainPauses(), "pause ended early");
				helper.assertValueEqual(ticks[0], GoalTests.count(villager, "goal_ticks"), "ticked while paused");
			})
			.thenSucceed();
	}

	@GameTest(template = "empty")
	public static void removedBehavior(GameTestHelper helper) {
		String goal = brainGoal("minecraft:villager", "minecraft:core", "true");
		Villager edited = spawn(helper, EntityType.VILLAGER, 1, brainScripts(helper, "goals/core", goal,
			"ai/villager", "{\"entities\": \"minecraft:villager\", \"brain\": {\"remove\": [\"ucmgametest:goals/core\"]}}"));
		Villager control = spawn(helper, EntityType.VILLAGER, 4, brainScripts(helper, "goals/core", goal));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(GoalTests.count(control, "goal_ticks") > 5, "control never ticked"))
			.thenExecute(() -> helper.assertValueEqual(0.0, GoalTests.count(edited, "goal_ticks"), "removed behavior ticked"))
			.thenSucceed();
	}

	@GameTest(template = "empty")
	public static void brainGoalErrors(GameTestHelper helper) {
		String body = "\"priority\": 0, \"can_start\": true}";
		Scripts scripts = load(helper,
			"goals/flags", "{\"entities\": \"minecraft:piglin\", \"selector\": \"brain\", \"activity\": \"fight\", \"flags\": [\"move\"], " + body,
			"goals/no_activity", "{\"entities\": \"minecraft:piglin\", \"selector\": \"brain\", " + body,
			"goals/pause", "{\"entities\": \"minecraft:piglin\", \"selector\": \"brain\", \"activity\": \"fight\", \"pause_brain\": true, " + body,
			"goals/not_brain", "{\"entities\": \"minecraft:piglin\", \"activity\": \"fight\", " + body);
		List<String> errors = scripts.errors().stream().map(e -> e.file().getPath() + " " + e.path()).sorted().toList();
		helper.assertValueEqual(List.of("goals/flags flags", "goals/no_activity activity", "goals/not_brain activity", "goals/pause pause_brain"),
			errors, "errors " + scripts.errors());
		helper.assertTrue(scripts.goals().isEmpty(), "a broken goal file still loaded");
		helper.succeed();
	}
}
