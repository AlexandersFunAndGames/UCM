package com.alexander.ucm.ai;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.mixin.BrainAccessor;
import com.google.common.collect.ImmutableList;
import com.mojang.datafixers.util.Pair;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.schedule.Activity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ScriptBehavior implements BehaviorControl<Mob> {
	private final ScriptGoal goal;
	private final GoalScript script;
	private Behavior.Status status = Behavior.Status.STOPPED;
	private Brain<?> brain;

	private ScriptBehavior(Mob mob, GoalScript script) {
		goal = new ScriptGoal(mob, script);
		this.script = script;
	}

	public ResourceLocation file() {
		return script.file;
	}

	public ScriptGoal goal() {
		return goal;
	}

	public static void add(Mob mob, Scripts scripts) {
		Brain<?> brain = mob.getBrain();
		List<ScriptBehavior> behaviors = new ArrayList<>();
		for (GoalScript script : scripts.goals(mob.getType())) {
			if (script.activity == null) continue;
			if (((BrainAccessor) brain).ucm$behaviors().isEmpty()) {
				script.warn(mob, "runs in the {} activity, but {} doesn't use a brain");
				continue;
			}
			if (!reachable(brain, script.activity, scripts.ai(mob.getType()))) {
				script.warn(mob, "runs in the {} activity, which the brain of {} never uses");
			}
			behaviors.add(new ScriptBehavior(mob, script));
		}
		if (behaviors.isEmpty()) return;
		((AiMob) mob).ucm$setBrainBehaviors(behaviors);
		attach(brain, behaviors);
	}

	public static void remove(Mob mob) {
		List<ScriptBehavior> behaviors = ((AiMob) mob).ucm$brainBehaviors();
		if (behaviors == null) return;
		((AiMob) mob).ucm$setBrainBehaviors(null);
		ServerLevel level = (ServerLevel) mob.level();
		for (ScriptBehavior behavior : behaviors) {
			behavior.doStop(level, mob, level.getGameTime());
			((BrainAccessor) behavior.brain).ucm$behaviors().computeIfPresent(behavior.script.priority, (priority, activities) -> {
				activities.computeIfPresent(behavior.script.activity, (activity, set) -> {
					set.remove(behavior);
					return set.isEmpty() ? null : set;
				});
				return activities.isEmpty() ? null : activities;
			});
			register(behavior.brain, behavior.script.activity, ImmutableList.of());
		}
	}

	// brains get rebuilt on load and on villager job changes
	public static void follow(AiMob mob, Brain<?> brain) {
		List<ScriptBehavior> behaviors = mob.ucm$brainBehaviors();
		if (behaviors == null || behaviors.get(0).brain == brain) return;
		attach(brain, behaviors);
	}

	private static void attach(Brain<?> brain, List<ScriptBehavior> behaviors) {
		for (ScriptBehavior behavior : behaviors) {
			behavior.brain = brain;
			register(brain, behavior.script.activity, ImmutableList.of(Pair.of(behavior.script.priority, behavior)));
		}
	}

	// lithium only drops its cache in this method, don't write the maps directly
	@SuppressWarnings("unchecked")
	private static void register(Brain<?> brain, Activity activity, ImmutableList<Pair<Integer, ScriptBehavior>> behaviors) {
		Map<Activity, Set<Pair<MemoryModuleType<?>, MemoryStatus>>> requirements = ((BrainAccessor) brain).ucm$requirements();
		Set<Pair<MemoryModuleType<?>, MemoryStatus>> had = requirements.get(activity);
		((Brain<Mob>) brain).addActivityAndRemoveMemoriesWhenStopped(activity, behaviors, had == null ? Set.of() : had, Set.of());
		// an empty requirement set would make the activity always valid
		if (had == null) requirements.remove(activity);
	}

	private static boolean reachable(Brain<?> brain, Activity activity, List<AiEdit> edits) {
		BrainAccessor access = (BrainAccessor) brain;
		if (access.ucm$coreActivities().contains(activity) || activity.equals(access.ucm$defaultActivity()) || Activities.uses(access, activity)) {
			return true;
		}
		return edits.stream().anyMatch(file -> file.activities.get(activity) instanceof Activities.Edit edit && (edit.added() || edit.requires() != null));
	}

	boolean winding() {
		return status == Behavior.Status.RUNNING && goal.winding();
	}

	@Override
	public Behavior.Status getStatus() {
		return status;
	}

	@Override
	public boolean tryStart(ServerLevel level, Mob mob, long time) {
		if (AiEdit.removed(mob, this) || !goal.canUse()) return false;
		status = Behavior.Status.RUNNING;
		goal.start();
		return true;
	}

	// unlike vanilla behaviors, stop when the activity ends
	@Override
	public void tickOrStop(ServerLevel level, Mob mob, long time) {
		if (status != Behavior.Status.RUNNING) return;
		if (mob.getBrain().isActive(script.activity) && goal.canContinueToUse()) goal.tick();
		else doStop(level, mob, time);
	}

	@Override
	public void doStop(ServerLevel level, Mob mob, long time) {
		if (status != Behavior.Status.RUNNING) return;
		status = Behavior.Status.STOPPED;
		goal.stop();
	}

	@Override
	public String debugString() {
		return script.file.toString();
	}
}
