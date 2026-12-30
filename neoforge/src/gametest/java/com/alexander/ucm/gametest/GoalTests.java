package com.alexander.ucm.gametest;

import com.alexander.ucm.ai.AiEdit;
import com.alexander.ucm.ai.GoalScript;
import com.alexander.ucm.ai.ScriptGoal;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.data.ScriptReloadListener;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Strike;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.store.DataKey;
import com.alexander.ucm.store.DataStore;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class GoalTests {
	static final Move.Hit STAGGER = Move.Hit.plain(InteractionHand.MAIN_HAND, 1, 0, 5, false, null).with(1, new Move.Interrupt(3, 15, null, null),
		null, null, null);

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	private static Scripts load(GameTestHelper helper, String... pathsAndJson) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		for (String key : List.of("goal_starts", "goal_ticks", "goal_stops")) {
			files.put(id("data/" + key), JsonParser.parseString("{\"type\": \"number\"}"));
		}
		for (int i = 0; i < pathsAndJson.length; i += 2) {
			files.put(id(pathsAndJson[i]), JsonParser.parseString(pathsAndJson[i + 1]));
		}
		return Scripts.load(files, Side.SERVER, helper.getLevel().registryAccess());
	}

	static double count(Entity entity, String key) {
		DataStore.Entry entry = PlatformHelper.getInstance().dataStore(entity).get(DataKey.active(id(key)));
		return entry == null ? 0 : ((Number) entry.value()).doubleValue();
	}

	private static Stream<WrappedGoal> goals(Mob mob) {
		return Stream.concat(mob.goalSelector.getAvailableGoals().stream(), mob.targetSelector.getAvailableGoals().stream());
	}

	private static List<ResourceLocation> ours(Mob mob) {
		return goals(mob).filter(goal -> goal.getGoal() instanceof ScriptGoal).map(goal -> ((ScriptGoal) goal.getGoal()).script().file()).toList();
	}

	private static void replace(Mob mob, Scripts scripts) {
		ScriptReloadListener.detach(mob);
		ScriptReloadListener.attach(mob, scripts);
	}

	static String counter(String key) {
		return "{\"type\": \"store\", \"key\": \"" + key
			+ "\", \"of\": \"$this\", \"value\": {\"type\": \"add\", \"a\": {\"type\": \"data\", \"key\": \"" + key
			+ "\", \"of\": \"$this\"}, \"b\": 1}}";
	}

	// husks so the zombie_jump event doesn't bounce them off the ground
	@GameTest(template = "empty", timeoutTicks = 200)
	public static void lunge(GameTestHelper helper) {
		Husk husk = helper.spawn(EntityType.HUSK, 1, 1, 2);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 5, 1, 2);
		husk.setTarget(pig);
		helper.assertValueEqual(List.of(id("goals/husk_lunge")), ours(husk), "lunge goal on the husk");
		long[] start = {-1};
		boolean[] leapt = {false};
		helper.onEachTick(() -> {
			if (start[0] < 0) {
				if (count(husk, "lunge_starts") > 0) start[0] = helper.getTick();
				return;
			}
			long since = helper.getTick() - start[0];
			Vec3 motion = husk.getDeltaMovement();
			Vec3 toPig = pig.position().subtract(husk.position());
			if (since <= 20 && !husk.onGround() && motion.x * toPig.x + motion.z * toPig.z > 0) leapt[0] = true;
			helper.assertValueEqual(1.0, count(husk, "lunge_starts"), "lunge starts " + since + " ticks after the first");
			if (count(husk, "lunge_hits") > 0 && husk.onGround() && husk.distanceTo(pig) < 3.5) {
				pig.teleportTo(husk.getX() + (husk.getX() < helper.absoluteVec(new Vec3(4.5, 0, 0)).x ? 4 : -4), husk.getY(), husk.getZ());
			}
			if (since < 60) return;
			helper.assertTrue(leapt[0], "husk never leapt at the pig");
			helper.assertValueEqual(1.0, count(husk, "lunge_hits"), "lunge hits");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void reloadSwapsGoals(GameTestHelper helper) {
		Scripts a = load(helper, "goals/a", """
			{"entities": "minecraft:pig", "priority": 0, "can_start": true, "stop": [%s]}""".formatted(counter("goal_stops")));
		Scripts b = load(helper, "goals/b", """
			{"entities": "minecraft:pig", "selector": "target", "priority": 3, "flags": ["target"], "can_start": false}""");
		helper.assertTrue(a.errors().isEmpty() && b.errors().isEmpty(), "unexpected errors: " + a.errors() + b.errors());
		Pig pig = helper.spawn(EntityType.PIG, 2, 1, 2);
		long vanilla = goals(pig).filter(goal -> !(goal.getGoal() instanceof ScriptGoal)).count();
		replace(pig, a);
		helper.assertValueEqual(List.of(id("goals/a")), ours(pig), "goals after a");
		helper.succeedWhen(() -> {
			helper.assertTrue(goals(pig).anyMatch(goal -> goal.isRunning() && goal.getGoal() instanceof ScriptGoal), "a isn't running yet");
			replace(pig, b);
			helper.assertValueEqual(List.of(id("goals/b")), ours(pig), "goals after b");
			helper.assertValueEqual(1.0, count(pig, "goal_stops"), "a's stop actions");
			helper.assertValueEqual(vanilla, goals(pig).filter(goal -> !(goal.getGoal() instanceof ScriptGoal)).count(), "vanilla goal count");
		});
	}

	private static Scripts bite(GameTestHelper helper, String windup) {
		Scripts scripts = load(helper, "goals/bite", """
			{"entities": "minecraft:pig", "priority": 0, "cooldown": 10, "can_start": true, "phases": [
				{"name": "wind", "duration": 0.5%s, "start": [%s]},
				{"name": "strike", "duration": 3, "tick": [%s]}],
			"stop": [%s]}""".formatted(windup, counter("goal_starts"), counter("goal_ticks"), counter("goal_stops")));
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		return scripts;
	}

	private static boolean running(Mob mob) {
		return goals(mob).anyMatch(goal -> goal.isRunning() && goal.getGoal() instanceof ScriptGoal);
	}

	@GameTest(template = "empty", timeoutTicks = 60)
	public static void interruptEndsAWindup(GameTestHelper helper) {
		Pig winding = helper.spawn(EntityType.PIG, 2, 1, 2);
		Pig plain = helper.spawn(EntityType.PIG, 4, 1, 2);
		replace(winding, bite(helper, ", \"windup\": true"));
		replace(plain, bite(helper, ""));
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		helper.runAfterDelay(5, () -> {
			helper.assertTrue(running(winding) && running(plain), "goals aren't running");
			float base = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
			helper.assertTrue(Hits.attack(player, winding, STAGGER, true, null, Strike.NONE), "interrupt hit didn't hurt");
			helper.assertTrue(Hits.attack(player, plain, STAGGER, true, null, Strike.NONE), "plain hit didn't hurt");
			helper.assertTrue(Math.abs(plain.getMaxHealth() - plain.getHealth() - base) < 0.01F,
				"plain damage " + (plain.getMaxHealth() - plain.getHealth()));
			helper.assertTrue(Math.abs(winding.getMaxHealth() - winding.getHealth() - base * 3) < 0.01F,
				"interrupt damage " + (winding.getMaxHealth() - winding.getHealth()));
			helper.assertFalse(running(winding), "windup goal kept running");
			helper.assertValueEqual(1.0, count(winding, "goal_stops"), "stop actions");
			helper.assertTrue(running(plain), "plain goal was stopped");
			helper.assertValueEqual(0.0, count(plain, "goal_stops"), "plain stop actions");
		});
		helper.runAfterDelay(12, () -> {
			helper.assertTrue(Hits.stunned(winding), "interrupt stun ended with the hit's own");
			helper.assertFalse(Hits.stunned(plain), "plain stun lasted past the hit's own");
		});
		helper.runAfterDelay(40, () -> {
			helper.assertValueEqual(0.0, count(winding, "goal_ticks"), "strike phase ran after the interrupt");
			helper.assertValueEqual(1.0, count(winding, "goal_starts"), "goal restarted through the cooldown");
			helper.assertTrue(count(plain, "goal_ticks") > 0, "plain goal never reached its strike");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void attackBlockInterrupts(GameTestHelper helper) {
		String hit = """
			{"params": {"a": "living", "t": "living"}, "body": [{"type": "attack", "attacker": "$a", "target": "$t", "damage": 0.1,
				"ignore_iframes": true%s}]}""";
		Scripts scripts = load(helper, "functions/winding", """
			{"params": {"e": "living"}, "returns": "boolean", "value": {"type": "winding_up", "of": "$e"}}""",
			"functions/plain", hit.formatted(""), "functions/interrupt", hit.formatted(", \"interrupt\": true"));
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Pig calm = helper.spawn(EntityType.PIG, 6, 1, 2);
		replace(calm, bite(helper, ""));
		Pig first = helper.spawn(EntityType.PIG, 2, 1, 2), second = helper.spawn(EntityType.PIG, 4, 1, 2);
		Map<Pig, LivingEntity> attackers = Map.of(first, helper.makeMockPlayer(GameType.SURVIVAL), second,
			helper.spawnWithNoFreeWill(EntityType.HUSK, 4, 1, 4));
		attackers.keySet().forEach(pig -> replace(pig, bite(helper, ", \"windup\": true")));
		helper.runAfterDelay(5, () -> {
			attackers.forEach((pig, attacker) -> {
				String who = attacker instanceof Player ? "player" : "mob";
				run(scripts, "plain", attacker, pig);
				helper.assertTrue(running(pig), "a plain hit from a " + who + " ended the windup");
				helper.assertValueEqual(true, run(scripts, "winding", pig), "winding_up in the windup");
				run(scripts, "interrupt", attacker, pig);
				helper.assertFalse(running(pig), "the windup went on after an interrupt from a " + who);
				helper.assertValueEqual(false, run(scripts, "winding", pig), "winding_up after the interrupt");
				run(scripts, "interrupt", attacker, calm);
			});
			helper.assertTrue(running(calm), "an interrupt ended a goal without a windup");
			helper.assertValueEqual(false, run(scripts, "winding", calm), "winding_up without a windup");
			helper.succeed();
		});
	}

	private static Object run(Scripts scripts, String function, Object... args) {
		return scripts.function(id(function)).invoke(new Ctx(0, 100_000), args);
	}

	@GameTest(template = "empty", timeoutTicks = 60)
	public static void stopKnowsAnInterrupt(GameTestHelper helper) {
		Scripts scripts = load(helper, "goals/slam", """
			{"entities": "minecraft:pig", "priority": 0, "cooldown": 10, "can_start": true, "phases": [
				{"name": "wind", "duration": 0.5, "windup": true, "start": [{"type": "play_animation", "of": "$this",
					"animation": "ucmgametest:test.loop"}]}],
			"stop": [%s, {"type": "if", "condition": "$interrupted", "then": [%s]}]}""".formatted(counter("goal_stops"), counter("goal_ticks")));
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Pig hit = helper.spawn(EntityType.PIG, 2, 1, 2);
		Pig plain = helper.spawn(EntityType.PIG, 4, 1, 2);
		replace(hit, scripts);
		replace(plain, scripts);
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		helper.runAfterDelay(5, () -> {
			helper.assertValueEqual(1, Animator.active(hit).size(), "windup animations");
			Hits.attack(player, hit, STAGGER, true, null, Strike.NONE);
			helper.assertValueEqual(1.0, count(hit, "goal_stops"), "stops after the hit");
			helper.assertValueEqual(1.0, count(hit, "goal_ticks"), "$interrupted after the hit");
			helper.assertValueEqual(0, Animator.active(hit).size(), "animations after the hit");
		});
		helper.runAfterDelay(20, () -> {
			helper.assertValueEqual(1.0, count(plain, "goal_stops"), "stops after a normal end");
			helper.assertValueEqual(0.0, count(plain, "goal_ticks"), "$interrupted after a normal end");
			helper.assertValueEqual(1, Animator.active(plain).size(), "animations after a normal end");
			helper.succeed();
		});
	}

	@GameTest(template = "empty", timeoutTicks = 60)
	public static void reloadKeepsCooldowns(GameTestHelper helper) {
		String[] file = {"goals/once", """
			{"entities": "minecraft:pig", "priority": 0, "cooldown": 10, "can_start": true, "can_continue": false, "start": [%s], "stop": [%s]}"""
			.formatted(counter("goal_starts"), counter("goal_stops"))};
		Pig pig = helper.spawn(EntityType.PIG, 2, 1, 2);
		replace(pig, load(helper, file));
		helper.runAfterDelay(10, () -> {
			helper.assertValueEqual(1.0, count(pig, "goal_stops"), "stops before the reload");
			replace(pig, load(helper, file));
			double left = ours(pig, "goals/once").cooldownSeconds();
			helper.assertTrue(left > 9 && left < 10, "cooldown left " + left);
		});
		helper.runAfterDelay(20, () -> {
			helper.assertValueEqual(1.0, count(pig, "goal_starts"), "starts after the reload");
			replace(pig, load(helper, file[0], file[1].replace("\"cooldown\": 10", "\"cooldown\": 12")));
		});
		helper.runAfterDelay(30, () -> {
			helper.assertValueEqual(2.0, count(pig, "goal_starts"), "starts after editing the file");
			helper.succeed();
		});
	}

	// $wait is still 0 at the start, a cooldown of 2 means it was read at the stop
	@GameTest(template = "empty", timeoutTicks = 80)
	public static void cooldownFromABlock(GameTestHelper helper) {
		Scripts scripts = load(helper, "goals/once", """
			{"entities": "minecraft:pig", "priority": 0, "cooldown": {"type": "add", "a": "$wait", "b": 1}, "state": {"wait": "number"},
				"can_start": true, "can_continue": false,
			"start": [%s, {"type": "set_var", "name": "wait", "value": 1}], "stop": [%s]}""".formatted(counter("goal_starts"), counter("goal_stops")));
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Pig pig = helper.spawn(EntityType.PIG, 2, 1, 2);
		replace(pig, scripts);
		long[] stopped = {-1};
		helper.onEachTick(() -> {
			if (stopped[0] < 0 && count(pig, "goal_stops") > 0) stopped[0] = helper.getTick();
			if (count(pig, "goal_starts") < 2) return;
			long since = helper.getTick() - stopped[0];
			helper.assertTrue(since >= 40 && since < 50, "started again after " + since + " ticks");
			helper.succeed();
		});
	}

	@GameTest(template = "empty", timeoutTicks = 60)
	public static void canStartReadsState(GameTestHelper helper) {
		Scripts scripts = load(helper, "types/manager", "{\"fields\": {\"ready\": {\"type\": \"boolean\", \"default\": true}}}",
			"goals/state", """
				{"entities": "minecraft:pig", "priority": 0, "state": {"m": "manager", "seen": "list<entity>"},
					"can_start": {"type": "and", "a": {"type": "get_field", "of": "$m", "field": "ready"},
						"b": {"type": "equals", "a": {"type": "list_size", "list": "$seen"}, "b": 0}},
					"start": [%s]}""".formatted(counter("goal_starts")));
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Pig pig = helper.spawn(EntityType.PIG, 2, 1, 2);
		replace(pig, scripts);
		helper.succeedWhen(() -> helper.assertTrue(count(pig, "goal_starts") > 0, "never started"));
	}

	@GameTest(template = "empty", timeoutTicks = 60)
	public static void canStartCalculatesFirst(GameTestHelper helper) {
		Scripts scripts = load(helper, "goals/math", """
			{"entities": "minecraft:pig", "priority": 0,
				"can_start": {"type": "do_then", "do": [{"type": "let", "name": "x", "value": 2}],
					"then": {"type": "greater", "a": "$x", "b": 1}},
				"start": [%s]}""".formatted(counter("goal_starts")));
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Pig pig = helper.spawn(EntityType.PIG, 2, 1, 2);
		replace(pig, scripts);
		helper.succeedWhen(() -> helper.assertTrue(count(pig, "goal_starts") > 0, "never started"));
	}

	@GameTest(template = "empty", timeoutTicks = 60)
	public static void reapplyKeepsGoalRunning(GameTestHelper helper) {
		String priority = "{\"entities\": \"minecraft:pig\", \"set_priority\": {\"ucmgametest:goals/hold\": %d}}";
		Scripts scripts = load(helper, "goals/hold", """
			{"entities": "minecraft:pig", "priority": 5, "can_start": true, "stop": [%s]}""".formatted(counter("goal_stops")),
			"ai/a", priority.formatted(12), "ai/b", priority.formatted(13));
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Pig pig = helper.spawn(EntityType.PIG, 2, 1, 2);
		replace(pig, scripts);
		helper.runAfterDelay(5, () -> {
			AiEdit.reapply(pig);
			helper.assertValueEqual(0.0, count(pig, "goal_stops"), "stops from reapply");
			WrappedGoal hold = goals(pig).filter(goal -> goal.getGoal() == ours(pig, "goals/hold")).findFirst().orElseThrow();
			helper.assertTrue(hold.isRunning(), "goal not running after reapply");
			helper.assertValueEqual(13, hold.getPriority(), "priority");
			helper.succeed();
		});
	}

	@GameTest(template = "empty")
	public static void goalWithoutPhases(GameTestHelper helper) {
		Scripts scripts = load(helper, "goals/count", """
			{"entities": "minecraft:pig", "priority": 0, "can_start": {"type": "less", "a": {"type": "data", "key": "goal_ticks", "of": "$this"}, "b": 5},
			"start": [%s], "tick": [%s], "stop": [%s]}""".formatted(counter("goal_starts"), counter("goal_ticks"), counter("goal_stops")));
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Pig pig = helper.spawn(EntityType.PIG, 2, 1, 2);
		replace(pig, scripts);
		helper.succeedWhen(() -> {
			helper.assertValueEqual(1.0, count(pig, "goal_stops"), "stops");
			helper.assertValueEqual(1.0, count(pig, "goal_starts"), "starts");
			helper.assertTrue(count(pig, "goal_ticks") >= 5, "ticks " + count(pig, "goal_ticks"));
		});
	}

	@GameTest(template = "empty")
	public static void attackWithoutDamage(GameTestHelper helper) {
		Scripts scripts = load(helper, "goals/peck", """
			{"entities": "minecraft:pig", "priority": 0, "can_start": true, "start": [{"type": "melee_attack", "attacker": "$this", "target": "$this"}]}""");
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Pig pig = helper.spawn(EntityType.PIG, 2, 1, 2);
		replace(pig, scripts);
		GoalScript goal = scripts.goals().get(0);
		helper.succeedWhen(() -> {
			helper.assertTrue(goal.failures() > 0, "melee_attack from a pig didn't fail");
			helper.assertTrue(goal.firstFailure().contains("attack damage"), "failure was " + goal.firstFailure());
			helper.assertTrue(pig.isAlive(), "pig died");
		});
	}

	private static ScriptGoal ours(Mob mob, String path) {
		return goals(mob).map(WrappedGoal::getGoal).filter(goal -> goal instanceof ScriptGoal script && script.script().file().equals(id(path)))
			.map(ScriptGoal.class::cast).findFirst().orElseThrow();
	}

	@GameTest(template = "empty", timeoutTicks = 60)
	public static void goalState(GameTestHelper helper) {
		Scripts scripts = load(helper, "goals/hold", """
			{"entities": "minecraft:pig", "priority": 0, "flags": ["move"], "can_start": true}""", "goals/waiting", """
			{"entities": "minecraft:pig", "priority": 1, "flags": ["move"], "can_start": true}""", "goals/once", """
			{"entities": "minecraft:pig", "priority": 2, "cooldown": 20, "can_start": true, "phases": [{"name": "a", "duration": 0.05}]}""");
		Mob pig = helper.spawn(EntityType.PIG, 1, 1, 1);
		replace(pig, scripts);
		helper.succeedWhen(() -> {
			double left = ours(pig, "goals/once").cooldownSeconds();
			helper.assertTrue(left > 17 && left <= 20, "cooldown left " + left);
			WrappedGoal blocker = ours(pig, "goals/waiting").blocker();
			helper.assertTrue(blocker != null && blocker.getGoal() == ours(pig, "goals/hold"), "blocker " + (blocker == null ? null : blocker.getGoal()));
		});
	}

	@GameTest(template = "empty")
	public static void goalErrors(GameTestHelper helper) {
		Scripts scripts = load(helper, "goals/bad_flag", """
			{"entities": "minecraft:pig", "priority": 0, "flags": ["move", "fly"], "can_start": true}""", "goals/bad_cooldown", """
			{"entities": "minecraft:pig", "priority": 0, "cooldown": {"type": "exists", "value": "$target"}, "can_start": true}""", "goals/no_start", """
			{"entities": "minecraft:pig", "priority": 0}""", "goals/bad_phase", """
			{"entities": "minecraft:pig", "priority": 0, "can_start": true, "phases": [{"name": "a"}, {"name": "b", "duration": 1}]}""", "goals/good", """
			{"entities": "minecraft:pig", "priority": 0, "can_start": true, "phases": [{"name": "a", "duration": 1}, {"name": "b"}]}""");
		List<String> errors = scripts.errors().stream().map(e -> e.file().getPath() + " " + e.path()).sorted().toList();
		helper.assertValueEqual(List.of("goals/bad_cooldown cooldown", "goals/bad_flag flags[1]", "goals/bad_phase phases[0]",
			"goals/no_start can_start"), errors, "errors " + scripts.errors());
		helper.assertValueEqual(List.of(id("goals/good")), scripts.goals().stream().map(GoalScript::file).toList(), "loaded goals");
		helper.succeed();
	}
}
