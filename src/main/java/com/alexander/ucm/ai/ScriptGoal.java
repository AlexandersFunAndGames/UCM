package com.alexander.ucm.ai;

import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Frame;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.store.DataKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.schedule.Activity;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ScriptGoal extends Goal {
	private final Mob mob;
	private final GoalScript script;
	private final Frame frame;
	private int phase;
	private int ticks;
	private boolean done;
	private boolean interrupted;
	private long cooldownEnd;
	private boolean refused;

	public ScriptGoal(Mob mob, GoalScript script) {
		this.mob = mob;
		this.script = script;
		frame = new Frame(script.frameSize);
		// can_start reads them before the first start
		resetState();
		setFlags(script.flags);
		AiMob.Cooldown saved = ((AiMob) mob).ucm$cooldowns().get(script.file);
		if (saved != null && saved.file().equals(script.json)) cooldownEnd = saved.end();
	}

	public GoalScript script() {
		return script;
	}

	public String phaseName() {
		return script.phases[phase].name();
	}

	public double phaseSeconds() {
		return ticks / 20.0;
	}

	public double cooldownSeconds() {
		return Math.max(0, cooldownEnd - mob.level().getGameTime()) / 20.0;
	}

	public boolean refused() {
		return refused;
	}

	@Nullable
	public Activity inactiveActivity() {
		return script.activity == null || mob.getBrain().isActive(script.activity) ? null : script.activity;
	}

	@Nullable
	public WrappedGoal blocker() {
		if (script.activity != null) return null;
		Set<WrappedGoal> goals = (script.target ? mob.targetSelector : mob.goalSelector).getAvailableGoals();
		// read from the selector, set_priority can change it
		int priority = goals.stream().filter(wrapped -> wrapped.getGoal() == this).findFirst().orElseThrow().getPriority();
		for (WrappedGoal other : goals) {
			if (!other.isRunning() || other.getGoal() == this || Collections.disjoint(other.getFlags(), getFlags())) continue;
			if (!other.isInterruptable() || other.getPriority() <= priority) return other;
		}
		return null;
	}

	public static boolean winding(Mob mob) {
		for (WrappedGoal wrapped : mob.goalSelector.getAvailableGoals()) {
			if (wrapped.isRunning() && wrapped.getGoal() instanceof ScriptGoal goal && goal.winding()) return true;
		}
		List<ScriptBehavior> behaviors = ((AiMob) mob).ucm$brainBehaviors();
		return behaviors != null && behaviors.stream().anyMatch(ScriptBehavior::winding);
	}

	public static void interrupt(Mob mob) {
		for (WrappedGoal wrapped : mob.goalSelector.getAvailableGoals()) {
			if (!wrapped.isRunning() || !(wrapped.getGoal() instanceof ScriptGoal goal) || !goal.winding()) continue;
			goal.cut();
			wrapped.stop();
		}
		List<ScriptBehavior> behaviors = ((AiMob) mob).ucm$brainBehaviors();
		if (behaviors == null) return;
		for (ScriptBehavior behavior : behaviors) {
			if (!behavior.winding()) continue;
			behavior.goal().cut();
			behavior.doStop((ServerLevel) mob.level(), mob, mob.level().getGameTime());
		}
	}

	// runs before the stop actions, those might play a flinch
	private void cut() {
		interrupted = true;
		for (int i = 0; i <= phase; i++) {
			for (ResourceLocation id : script.phases[i].ownAnimations()) Animator.stop(mob, id, 3);
		}
	}

	boolean winding() {
		return !done && script.phases[phase].windup();
	}

	public static void add(Mob mob, Scripts scripts) {
		for (GoalScript script : scripts.goals(mob.getType())) {
			if (script.activity != null) continue;
			(script.target ? mob.targetSelector : mob.goalSelector).addGoal(script.priority, new ScriptGoal(mob, script));
		}
	}

	public static void remove(Mob mob) {
		remove(mob.goalSelector);
		remove(mob.targetSelector);
	}

	public static List<Mob> loadedMobs(MinecraftServer server) {
		List<Mob> mobs = new ArrayList<>();
		for (ServerLevel level : server.getAllLevels()) {
			for (Entity entity : level.getAllEntities()) {
				if (entity instanceof Mob mob) mobs.add(mob);
			}
		}
		return mobs;
	}

	private static void remove(GoalSelector selector) {
		List<Goal> ours = selector.getAvailableGoals().stream().map(WrappedGoal::getGoal).filter(goal -> goal instanceof ScriptGoal).toList();
		ours.forEach(selector::removeGoal);
	}

	@Override
	public boolean canUse() {
		// stopping early on these poses discards the warden or cuts dig/emerge
		if (script.pauseBrain && (mob.hasPose(Pose.DIGGING) || mob.hasPose(Pose.EMERGING))) return false;
		if (mob.level().getGameTime() < cooldownEnd) return false;
		refused = !check(script.canStart);
		return !refused;
	}

	@Override
	public boolean canContinueToUse() {
		return !done && (script.canContinue == null || check(script.canContinue));
	}

	@Override
	public boolean isInterruptable() {
		return script.replaceable;
	}

	@Override
	public boolean requiresUpdateEveryTick() {
		return true;
	}

	private void resetState() {
		Ctx ctx = ctx();
		for (int i = 0; i < script.state.length; i++) {
			ctx.num(script.state[i], 0);
			ctx.obj(script.state[i], first(script.stateTypes[i]));
		}
	}

	@Nullable
	private static Object first(ValueType type) {
		if (type.isObject()) return DataKey.defaults(type);
		if (type.isList()) return List.of();
		if (type.isMap()) return Map.of();
		if (type == ValueType.ENTITY_ID) return DataKey.NOBODY;
		return type == ValueType.STRING ? "" : null;
	}

	@Override
	@SuppressWarnings("unchecked")
	public void start() {
		done = false;
		resetState();
		if (script.pauseBrain) {
			((AiMob) mob).ucm$changeBrainPauses(1);
			((Brain<Mob>) mob.getBrain()).stopAll((ServerLevel) mob.level(), mob);
		}
		enter(0);
	}

	@Override
	public void tick() {
		if (done) return;
		GoalScript.Phase current = script.phases[phase];
		ticks++;
		if (!run(current.tick())) return;
		boolean over = current.duration() >= 0 && ticks >= current.duration();
		if (!over && (current.until() == null || !check(current.until()))) return;
		if (phase + 1 < script.phases.length) enter(phase + 1);
		else done = true;
	}

	@Override
	public void stop() {
		done = true;
		cooldownEnd = mob.level().getGameTime() + (script.cooldownBlock == null ? script.cooldown : cooldownTicks());
		((AiMob) mob).ucm$cooldowns().put(script.file, new AiMob.Cooldown(script.json, cooldownEnd));
		if (script.pauseBrain) ((AiMob) mob).ucm$changeBrainPauses(-1);
		run(script.stop);
		interrupted = false;
		phase = 0;
		ticks = 0;
	}

	private int cooldownTicks() {
		try {
			return (int) Math.round(Mth.clamp(script.cooldownBlock.eval(ctx()), 0, Scripts.MAX_SECONDS) * 20);
		} catch (ScriptException e) {
			script.fail(e);
			// without a delay a goal that keeps failing here restarts every other tick
			return 20;
		}
	}

	private void enter(int index) {
		phase = index;
		ticks = 0;
		run(script.phases[index].start());
	}

	private Ctx ctx() {
		Ctx ctx = new Ctx(frame, PlatformHelper.getInstance().stepBudget());
		ctx.obj(script.self, mob);
		ctx.obj(script.level, mob.level());
		ctx.obj(script.targetSlot, target());
		ctx.num(script.time, ticks / 20.0);
		ctx.obj(script.phase, script.phases[phase].name());
		ctx.num(script.interrupted, interrupted ? 1 : 0);
		return ctx;
	}

	@Nullable
	private LivingEntity target() {
		Brain<?> brain = mob.getBrain();
		if (script.activity == null || !brain.checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED)) return mob.getTarget();
		return brain.getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null);
	}

	private boolean run(ActionNode actions) {
		try {
			actions.run(ctx());
			return true;
		} catch (ScriptException e) {
			script.fail(e);
			done = true;
			return false;
		}
	}

	private boolean check(BoolNode condition) {
		try {
			return condition.eval(ctx());
		} catch (ScriptException e) {
			script.fail(e);
			done = true;
			return false;
		}
	}
}
