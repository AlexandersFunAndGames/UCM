package com.alexander.ucm.gametest;

import com.alexander.ucm.ai.AiEdit;
import com.alexander.ucm.ai.AiMob;
import com.alexander.ucm.ai.ScriptGoal;
import com.alexander.ucm.data.ScriptReloadListener;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.mixin.BrainAccessor;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ScriptFunction;
import com.alexander.ucm.script.Side;
import com.google.common.collect.ImmutableList;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.behavior.TriggerGate;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class BrainTests {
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

	private static Object call(GameTestHelper helper, Scripts scripts, String function, Object... args) {
		ScriptFunction fn = scripts.function(id(function));
		helper.assertTrue(fn != null, function + " didn't load");
		return fn.invoke(new Ctx(0, 100_000), args);
	}

	private static String walkGoal(String extra) {
		return """
			{"entities": "minecraft:hoglin", "priority": 0, "flags": ["move"], "cooldown": 1000, %s
			"state": {"dest": "vec3"},
			"can_start": {"type": "greater", "a": {"type": "get", "property": "age", "of": "$this"}, "b": 20},
			"phases": [{"name": "walk", "duration": 2,
				"start": [{"type": "set_var", "name": "dest", "value": {"type": "vec_add",
					"a": {"type": "get", "property": "position", "of": "$this"}, "b": {"type": "vec3", "x": 4}}}],
				"tick": [{"type": "move_to", "of": "$this", "to": "$dest"}]}]}""".formatted(extra);
	}

	private static boolean goalRunning(Mob mob) {
		return mob.goalSelector.getAvailableGoals().stream().anyMatch(goal -> goal.isRunning() && goal.getGoal() instanceof ScriptGoal);
	}

	private static Hoglin hoglin(GameTestHelper helper, Scripts scripts) {
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Hoglin hoglin = helper.spawn(EntityType.HOGLIN, 1, 1, 2);
		ScriptReloadListener.detach(hoglin);
		ScriptReloadListener.attach(hoglin, scripts);
		return hoglin;
	}

	@GameTest(template = "empty", timeoutTicks = 200)
	public static void goalPausesBrain(GameTestHelper helper) {
		Hoglin hoglin = hoglin(helper, load(helper, "goals/walk", walkGoal("")));
		double[] startX = {Double.NaN};
		Pig[] pig = {null};
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (helper.getTick() >= 190) {
				helper.fail("stuck, goal started " + (pig[0] != null) + ", done " + done[0] + ", pauses " + ((AiMob) hoglin).ucm$brainPauses()
					+ ", activities " + hoglin.getBrain().getActiveActivities());
			}
			if (done[0]) {
				if (hoglin.getBrain().getRunningBehaviors().isEmpty()) return;
				helper.assertValueEqual(0, ((AiMob) hoglin).ucm$brainPauses(), "pauses left after the goal");
				helper.succeed();
				return;
			}
			if (!goalRunning(hoglin)) {
				if (pig[0] == null) return;
				helper.assertTrue(hoglin.getX() - startX[0] > 2, "hoglin only went from x " + startX[0] + " to " + hoglin.getX());
				List<LivingEntity> seen = hoglin.getBrain().getMemory(MemoryModuleType.NEAREST_LIVING_ENTITIES).orElse(List.of());
				helper.assertTrue(seen.contains(pig[0]), "sensors didn't see the pig while paused");
				done[0] = true;
				return;
			}
			if (pig[0] == null) {
				startX[0] = hoglin.getX();
				pig[0] = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 4);
				hoglin.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(helper.absolutePos(new BlockPos(1, 1, 0)), 1, 0));
			}
			helper.assertTrue(hoglin.getBrain().getRunningBehaviors().isEmpty(),
				"brain runs " + hoglin.getBrain().getRunningBehaviors() + " during the goal");
		});
	}

	@GameTest(template = "empty")
	public static void goalKeepsBrain(GameTestHelper helper) {
		Hoglin hoglin = hoglin(helper, load(helper, "goals/walk", walkGoal("\"pause_brain\": false,")));
		helper.succeedWhen(() -> {
			helper.assertTrue(goalRunning(hoglin), "goal isn't running");
			helper.assertFalse(hoglin.getBrain().getRunningBehaviors().isEmpty(), "brain is idle during the goal");
		});
	}

	@GameTest(template = "empty")
	public static void targetWritesBrain(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/target", """
			{"params": {"m": "mob", "t": "living"}, "body": [{"type": "set", "property": "target", "of": "$m", "value": "$t"}]}""");
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		for (Mob mob : List.of(helper.spawnWithNoFreeWill(EntityType.PIGLIN, 2, 1, 2), helper.spawnWithNoFreeWill(EntityType.WARDEN, 3, 1, 3))) {
			call(helper, scripts, "target", mob, pig);
			helper.assertTrue(mob.getTarget() == pig, mob.getType() + " target");
			helper.assertValueEqual(Optional.of(pig), mob.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET), mob.getType() + " attack_target");
			call(helper, scripts, "target", mob, null);
			helper.assertTrue(mob.getTarget() == null, mob.getType() + " target after clearing");
			helper.assertFalse(mob.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET), mob.getType() + " attack_target after clearing");
		}
		Mob zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 4, 1, 1);
		call(helper, scripts, "target", zombie, pig);
		helper.assertTrue(zombie.getTarget() == pig, "zombie target");
		helper.succeed();
	}

	@GameTest(template = "empty", timeoutTicks = 200)
	public static void reloadEndsPause(GameTestHelper helper) {
		Hoglin hoglin = hoglin(helper, load(helper, "goals/walk", walkGoal("")));
		boolean[] detached = {false};
		helper.onEachTick(() -> {
			if (!detached[0]) {
				if (!goalRunning(hoglin)) return;
				helper.assertValueEqual(1, ((AiMob) hoglin).ucm$brainPauses(), "pauses while the goal runs");
				ScriptReloadListener.detach(hoglin);
				detached[0] = true;
				helper.assertValueEqual(0, ((AiMob) hoglin).ucm$brainPauses(), "pauses after detach");
				return;
			}
			if (hoglin.getBrain().getRunningBehaviors().isEmpty()) return;
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void targetClearsCantReach(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/target", """
			{"params": {"m": "mob", "t": "living"}, "body": [{"type": "set", "property": "target", "of": "$m", "value": "$t"}]}""");
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 1);
		Piglin piglin = helper.spawnWithNoFreeWill(EntityType.PIGLIN, 2, 1, 2);
		piglin.getBrain().setMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE, 1L);
		call(helper, scripts, "target", piglin, pig);
		helper.assertFalse(piglin.getBrain().hasMemoryValue(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE), "stale cant_reach_walk_target_since");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void ramTargetRoundTrip(GameTestHelper helper) {
		Scripts scripts = load(helper, memoryFunctions("ram", "minecraft:ram_target", "vec3"));
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Goat goat = helper.spawnWithNoFreeWill(EntityType.GOAT, 1, 1, 1);
		Vec3 spot = helper.absoluteVec(new Vec3(2.5, 1, 4.5));
		call(helper, scripts, "set_ram", goat, spot);
		helper.assertValueEqual(Optional.of(spot), goat.getBrain().getMemory(MemoryModuleType.RAM_TARGET), "ram_target");
		helper.assertValueEqual(spot, call(helper, scripts, "get_ram", goat), "ram_target read back");
		helper.succeed();
	}

	private static String[] memoryFunctions(String name, String memory, String type) {
		return new String[] {
			"functions/set_" + name, """
				{"params": {"m": "living", "v": "%s"}, "body": [{"type": "set_memory", "memory": "%s", "of": "$m",
					"value": "$v"}]}""".formatted(type, memory),
			"functions/get_" + name, """
				{"params": {"m": "living"}, "returns": "%s", "result": {"type": "memory", "memory": "%s", "of": "$m"}}""".formatted(type, memory),
			"functions/has_" + name, """
				{"params": {"m": "living"}, "returns": "boolean", "result": {"type": "has_memory", "memory": "%s", "of": "$m"}}""".formatted(memory),
			"functions/forget_" + name, """
				{"params": {"m": "living"}, "body": [{"type": "forget_memory", "memory": "%s", "of": "$m"}]}""".formatted(memory)
		};
	}

	@GameTest(template = "empty")
	public static void memoryRoundTrip(GameTestHelper helper) {
		List<String> files = new ArrayList<>();
		for (String[] set : List.of(
			memoryFunctions("attack", "minecraft:attack_target", "living"),
			memoryFunctions("angry", "minecraft:angry_at", "entity"),
			memoryFunctions("walk", "minecraft:walk_target", "vec3"),
			memoryFunctions("celebrate", "minecraft:celebrate_location", "vec3"),
			memoryFunctions("admiring", "minecraft:admiring_disabled", "boolean"),
			memoryFunctions("sniff", "minecraft:sniff_cooldown", "boolean"),
			memoryFunctions("reach", "minecraft:time_trying_to_reach_admire_item", "number"))) {
			files.addAll(List.of(set));
		}
		Scripts scripts = load(helper, files.toArray(String[]::new));
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Piglin piglin = helper.spawnWithNoFreeWill(EntityType.PIGLIN, 1, 1, 1);
		Warden warden = helper.spawnWithNoFreeWill(EntityType.WARDEN, 3, 1, 3);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 3);
		Brain<?> brain = piglin.getBrain();

		helper.assertTrue(call(helper, scripts, "get_attack", piglin) == null, "attack_target before setting");
		helper.assertValueEqual(false, call(helper, scripts, "has_attack", piglin), "has attack_target before setting");
		call(helper, scripts, "set_attack", piglin, pig);
		helper.assertValueEqual(Optional.of(pig), brain.getMemory(MemoryModuleType.ATTACK_TARGET), "attack_target");
		helper.assertTrue(call(helper, scripts, "get_attack", piglin) == pig, "attack_target read back");
		helper.assertValueEqual(true, call(helper, scripts, "has_attack", piglin), "has attack_target");
		call(helper, scripts, "forget_attack", piglin);
		helper.assertValueEqual(false, call(helper, scripts, "has_attack", piglin), "attack_target forgotten");
		call(helper, scripts, "set_attack", piglin, pig);
		call(helper, scripts, "set_attack", piglin, null);
		helper.assertFalse(brain.hasMemoryValue(MemoryModuleType.ATTACK_TARGET), "attack_target set to nothing");

		call(helper, scripts, "set_angry", piglin, pig);
		helper.assertValueEqual(Optional.of(pig.getUUID()), brain.getMemory(MemoryModuleType.ANGRY_AT), "angry_at uuid");
		helper.assertTrue(call(helper, scripts, "get_angry", piglin) == pig, "angry_at read back as the pig");

		Vec3 spot = helper.absoluteVec(new Vec3(2.5, 1, 4.5));
		BlockPos block = BlockPos.containing(spot);
		call(helper, scripts, "set_walk", piglin, spot);
		WalkTarget walk = brain.getMemory(MemoryModuleType.WALK_TARGET).orElseThrow();
		helper.assertValueEqual(block, walk.getTarget().currentBlockPosition(), "walk_target position");
		helper.assertValueEqual(1.0F, walk.getSpeedModifier(), "walk_target speed");
		helper.assertValueEqual(0, walk.getCloseEnoughDist(), "walk_target close enough");
		helper.assertValueEqual(Vec3.atBottomCenterOf(block), call(helper, scripts, "get_walk", piglin), "walk_target read back");

		call(helper, scripts, "set_celebrate", piglin, spot);
		helper.assertValueEqual(Optional.of(block), brain.getMemory(MemoryModuleType.CELEBRATE_LOCATION), "celebrate_location");
		helper.assertValueEqual(Vec3.atBottomCenterOf(block), call(helper, scripts, "get_celebrate", piglin), "celebrate_location read back");

		call(helper, scripts, "set_admiring", piglin, false);
		helper.assertValueEqual(Optional.of(false), brain.getMemory(MemoryModuleType.ADMIRING_DISABLED), "admiring_disabled false");
		helper.assertValueEqual(false, call(helper, scripts, "get_admiring", piglin), "admiring_disabled read back");
		call(helper, scripts, "set_admiring", piglin, true);
		helper.assertValueEqual(true, call(helper, scripts, "get_admiring", piglin), "admiring_disabled true read back");

		call(helper, scripts, "set_sniff", warden, true);
		helper.assertValueEqual(Optional.of(Unit.INSTANCE), warden.getBrain().getMemory(MemoryModuleType.SNIFF_COOLDOWN), "sniff_cooldown");
		helper.assertValueEqual(true, call(helper, scripts, "get_sniff", warden), "sniff_cooldown read back");
		call(helper, scripts, "set_sniff", warden, false);
		helper.assertFalse(warden.getBrain().hasMemoryValue(MemoryModuleType.SNIFF_COOLDOWN), "sniff_cooldown set false");

		call(helper, scripts, "set_reach", piglin, 7.0);
		helper.assertValueEqual(Optional.of(7), brain.getMemory(MemoryModuleType.TIME_TRYING_TO_REACH_ADMIRE_ITEM), "time_trying_to_reach_admire_item");
		helper.assertValueEqual(7.0, call(helper, scripts, "get_reach", piglin), "time_trying_to_reach_admire_item read back");

		try {
			call(helper, scripts, "get_attack", pig);
			helper.fail("reading attack_target of a pig didn't fail");
		} catch (ScriptException e) {
			helper.assertTrue(e.getMessage().contains("minecraft:attack_target"), "pig error was " + e.getMessage());
		}
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void memoryExpires(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/disable", """
			{"params": {"m": "living"}, "body": [{"type": "set_memory", "memory": "minecraft:admiring_disabled", "of": "$m", "value": true,
				"expiry": 5}]}""");
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Piglin piglin = helper.spawn(EntityType.PIGLIN, 1, 1, 1);
		call(helper, scripts, "disable", piglin);
		helper.assertValueEqual(5L, piglin.getBrain().getTimeUntilExpiry(MemoryModuleType.ADMIRING_DISABLED), "expiry");
		helper.succeedWhen(() -> helper.assertFalse(piglin.getBrain().hasMemoryValue(MemoryModuleType.ADMIRING_DISABLED),
			"admiring_disabled is still there"));
	}

	@GameTest(template = "empty")
	public static void memoryErrors(GameTestHelper helper) {
		Scripts scripts = load(helper, "functions/unknown", """
			{"params": {"m": "living"}, "returns": "boolean", "result": {"type": "memory", "memory": "minecraft:not_a_memory", "of": "$m"}}""",
				"functions/unsupported", """
			{"params": {"m": "living"}, "body": [{"type": "set_memory", "memory": "minecraft:nearest_visible_living_entities", "of": "$m",
				"value": true}]}""");
		List<String> errors = scripts.errors().stream().map(e -> e.file().getPath() + " " + e.message()).sorted().toList();
		helper.assertValueEqual(2, errors.size(), "errors " + errors);
		helper.assertTrue(errors.get(0).startsWith("functions/unknown") && errors.get(0).contains("minecraft:not_a_memory"),
			"unknown memory error " + errors.get(0));
		helper.assertTrue(errors.get(1).startsWith("functions/unsupported") && errors.get(1).contains("minecraft:nearest_visible_living_entities"),
			"unsupported error " + errors.get(1));
		helper.succeed();
	}

	private static Map<String, List<String>> names(LivingEntity mob) {
		Map<String, List<String>> names = new HashMap<>();
		((BrainAccessor) mob.getBrain()).ucm$behaviors().values().forEach(activities -> activities.forEach((activity, behaviors) ->
			behaviors.forEach(behavior -> addNames(names.computeIfAbsent(activity.getName(), key -> new ArrayList<>()), behavior))));
		return names;
	}

	private static void addNames(List<String> names, BehaviorControl<?> behavior) {
		names.add(AiEdit.name(behavior));
		AiEdit.children(behavior).forEach(child -> addNames(names, child));
	}

	private static List<BehaviorControl<?>> behaviors(LivingEntity mob, String activity, String name) {
		List<BehaviorControl<?>> found = new ArrayList<>();
		((BrainAccessor) mob.getBrain()).ucm$behaviors().values().forEach(activities -> activities.forEach((key, behaviors) -> {
			if (key.getName().equals(activity)) behaviors.forEach(behavior -> collect(found, behavior, name));
		}));
		return found;
	}

	private static void collect(List<BehaviorControl<?>> found, BehaviorControl<?> behavior, String name) {
		if (AiEdit.name(behavior).equals(name)) found.add(behavior);
		AiEdit.children(behavior).forEach(child -> collect(found, child, name));
	}

	@GameTest(template = "empty")
	public static void behaviorNames(GameTestHelper helper) {
		Map<String, List<String>> hoglin = names(helper.spawn(EntityType.HOGLIN, 1, 1, 1));
		helper.assertTrue(hoglin.get("core").containsAll(List.of("LookAtTargetSink", "MoveToTargetSink")), "hoglin core " + hoglin.get("core"));
		helper.assertTrue(hoglin.get("idle").containsAll(List.of("StartAttacking", "RunOne", "RandomStroll", "DoNothing")),
			"hoglin idle " + hoglin.get("idle"));
		helper.assertTrue(hoglin.get("fight").containsAll(List.of("MeleeAttack", "SetWalkTargetFromAttackTargetIfTargetOutOfReach",
			"StopAttackingIfTargetInvalid")), "hoglin fight " + hoglin.get("fight"));
		List<String> piglin = names(helper.spawn(EntityType.PIGLIN, 3, 1, 1)).values().stream().flatMap(List::stream).toList();
		helper.assertTrue(piglin.containsAll(List.of("MeleeAttack", "StartAttacking")), "piglin " + piglin);
		List<String> warden = names(helper.spawn(EntityType.WARDEN, 1, 1, 3)).values().stream().flatMap(List::stream).toList();
		helper.assertTrue(warden.containsAll(List.of("Roar", "SonicBoom", "Sniffing")), "warden " + warden);
		for (List<String> names : List.of(piglin, warden, hoglin.values().stream().flatMap(List::stream).toList())) {
			helper.assertTrue(names.stream().noneMatch(name -> name.contains("BehaviorBuilder") || name.contains("OneShot")),
				"unnamed behaviors in " + names);
		}
		helper.succeed();
	}

	@GameTest(template = "empty", timeoutTicks = 300)
	public static void removedBehaviorNeverRuns(GameTestHelper helper) {
		Hoglin hoglin = hoglin(helper, load(helper, "ai/hoglin", """
			{"entities": "minecraft:hoglin", "brain": {"remove": ["MeleeAttack", "NotABehavior"]}}"""));
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 1, 4);
		hoglin.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, pig);
		helper.startSequence()
			.thenExecuteFor(100, () -> {
				helper.assertValueEqual(pig.getMaxHealth(), pig.getHealth(), "pig health with MeleeAttack removed");
				helper.assertFalse(hoglin.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_COOLING_DOWN), "hoglin attacked");
			})
			.thenExecute(() -> {
				helper.assertTrue(hoglin.isWithinMeleeAttackRange(pig), "hoglin never got in reach");
				ScriptReloadListener.detach(hoglin);
				ScriptReloadListener.attach(hoglin, load(helper));
			})
			.thenWaitUntil(() -> helper.assertTrue(pig.getHealth() < pig.getMaxHealth(), "pig not hurt after the edit went away"))
			.thenSucceed();
	}

	@GameTest(template = "empty")
	public static void removeByActivity(GameTestHelper helper) {
		Hoglin hoglin = hoglin(helper, load(helper, "ai/hoglin", """
			{"entities": "minecraft:hoglin", "brain": {"remove": ["idle/MeleeAttack", "minecraft:fight/StopAttackingIfTargetInvalid",
				"idle/RandomStroll"]}}"""));
		for (BehaviorControl<?> melee : behaviors(hoglin, "fight", "MeleeAttack")) {
			helper.assertFalse(AiEdit.removed(hoglin, melee), "idle/MeleeAttack removed the fight one");
		}
		helper.assertTrue(behaviors(hoglin, "fight", "StopAttackingIfTargetInvalid").stream().allMatch(behavior -> AiEdit.removed(hoglin, behavior)),
			"fight StopAttackingIfTargetInvalid kept");
		helper.assertTrue(behaviors(hoglin, "idle", "RandomStroll").stream().allMatch(behavior -> AiEdit.removed(hoglin, behavior)),
			"RandomStroll inside RunOne kept");
		helper.assertFalse(behaviors(hoglin, "idle", "RunOne").stream().anyMatch(behavior -> AiEdit.removed(hoglin, behavior)), "RunOne itself removed");
		ScriptReloadListener.detach(hoglin);
		ScriptReloadListener.attach(hoglin, load(helper));
		helper.assertFalse(behaviors(hoglin, "idle", "RandomStroll").stream().anyMatch(behavior -> AiEdit.removed(hoglin, behavior)),
			"RandomStroll still removed after reload");
		helper.succeed();
	}

	@SuppressWarnings("unchecked")
	private static boolean startLookSink(GameTestHelper helper, Villager villager) {
		List<BehaviorControl<?>> sinks = behaviors(villager, "core", "LookAtTargetSink");
		helper.assertValueEqual(1, sinks.size(), "LookAtTargetSink count");
		villager.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(villager.blockPosition().above(2)));
		return ((BehaviorControl<LivingEntity>) sinks.get(0)).tryStart(helper.getLevel(), villager, helper.getLevel().getGameTime());
	}

	@GameTest(template = "empty")
	public static void removalSurvivesNewBrain(GameTestHelper helper) {
		Scripts scripts = load(helper, "ai/villager", """
			{"entities": "minecraft:villager", "brain": {"remove": ["core/LookAtTargetSink"]}}""");
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		helper.assertTrue(startLookSink(helper, helper.spawn(EntityType.VILLAGER, 3, 1, 3)), "plain villager didn't start LookAtTargetSink");
		Villager villager = helper.spawn(EntityType.VILLAGER, 1, 1, 1);
		ScriptReloadListener.detach(villager);
		ScriptReloadListener.attach(villager, scripts);
		helper.assertFalse(startLookSink(helper, villager), "started with the edit");
		Brain<?> first = villager.getBrain();
		BehaviorControl<?> old = behaviors(villager, "core", "LookAtTargetSink").get(0);
		villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.FARMER));
		villager.refreshBrain(helper.getLevel());
		helper.assertTrue(villager.getBrain() != first, "refreshBrain kept the old brain");
		helper.assertFalse(startLookSink(helper, villager), "started after refreshBrain");
		helper.assertFalse(AiEdit.removed(villager, old), "still holding the old brain's behaviors");
		Brain<?> second = villager.getBrain();
		villager.load(villager.saveWithoutId(new CompoundTag()));
		helper.assertTrue(villager.getBrain() != second, "load kept the old brain");
		helper.assertFalse(startLookSink(helper, villager), "started after load");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void triggerGateChildNames(GameTestHelper helper) {
		Map<String, List<String>> villager = names(helper.spawn(EntityType.VILLAGER, 1, 1, 1));
		helper.assertTrue(villager.get("meet").containsAll(List.of("TriggerGate", "StrollAroundPoi", "SocializeAtBell")),
			"villager meet " + villager.get("meet"));
		// raid's gate sits inside sequence(triggerIf, ...)
		helper.assertTrue(villager.get("raid").containsAll(List.of("TriggerGate", "MoveToSkySeeingSpot", "VillageBoundRandomStroll")),
			"villager raid " + villager.get("raid"));
		helper.succeed();
	}

	abstract static class Counted extends OneShot<LivingEntity> {
		int triggered;

		@Override
		public boolean trigger(ServerLevel level, LivingEntity entity, long time) {
			triggered++;
			return true;
		}
	}

	static final class GateA extends Counted {
	}

	static final class GateB extends Counted {
	}

	private static void triggerGate(GameTestHelper helper, OneShot<LivingEntity> gate, Villager villager, Counted... children) {
		for (Counted child : children) child.triggered = 0;
		for (int i = 0; i < 20; i++) gate.trigger(helper.getLevel(), villager, helper.getLevel().getGameTime());
	}

	@GameTest(template = "empty")
	public static void removeTriggerGateChild(GameTestHelper helper) {
		Scripts scripts = load(helper, "ai/villager", """
			{"entities": "minecraft:villager", "brain": {"remove": ["GateA", "meet/SocializeAtBell"]}}""");
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Villager villager = helper.spawn(EntityType.VILLAGER, 1, 1, 1);
		GateA a = new GateA();
		GateB b = new GateB();
		OneShot<LivingEntity> gate = TriggerGate.triggerOneShuffled(List.of(Pair.of(a, 1), Pair.of(b, 1)));
		villager.getBrain().addActivity(Activity.FIGHT, ImmutableList.of(Pair.of(9, gate)));
		triggerGate(helper, gate, villager, a, b);
		helper.assertTrue(a.triggered > 0, "GateA never triggered without the edit");
		ScriptReloadListener.detach(villager);
		ScriptReloadListener.attach(villager, scripts);
		helper.assertTrue(AiEdit.removed(villager, a), "GateA kept");
		helper.assertFalse(AiEdit.removed(villager, b), "GateB removed");
		helper.assertFalse(AiEdit.removed(villager, gate), "the gate itself removed");
		triggerGate(helper, gate, villager, a, b);
		helper.assertValueEqual(0, a.triggered, "GateA triggers with the edit");
		helper.assertValueEqual(20, b.triggered, "GateB triggers with the edit");
		List<BehaviorControl<?>> socialize = behaviors(villager, "meet", "SocializeAtBell");
		helper.assertTrue(!socialize.isEmpty() && socialize.stream().allMatch(behavior -> AiEdit.removed(villager, behavior)),
			"SocializeAtBell inside the meet TriggerGate kept");
		helper.assertFalse(behaviors(villager, "meet", "StrollAroundPoi").stream().anyMatch(behavior -> AiEdit.removed(villager, behavior)),
			"StrollAroundPoi removed");
		helper.assertFalse(behaviors(villager, "meet", "TriggerGate").stream().anyMatch(behavior -> AiEdit.removed(villager, behavior)),
			"meet TriggerGate itself removed");
		helper.succeed();
	}
}
