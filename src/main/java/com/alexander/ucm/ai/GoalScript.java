package com.alexander.ucm.ai;

import com.alexander.ucm.Constants;
import com.alexander.ucm.event.EntityFilter;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.ValueType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.Goal;

import javax.annotation.Nullable;
import java.util.EnumSet;

public final class GoalScript {
	final ResourceLocation file;
	final EntityFilter filter;
	final boolean target;
	final int priority;
	final EnumSet<Goal.Flag> flags;
	final boolean interruptible;
	final boolean pauseBrain;
	final int cooldown;
	final int frameSize;
	final int self;
	final int level;
	final int targetSlot;
	final int time;
	final int phase;
	final int[] state;
	final ValueType[] stateTypes;
	final BoolNode canStart;
	@Nullable
	final BoolNode canContinue;
	final Phase[] phases;
	final ActionNode stop;
	private int failures;
	@Nullable
	private String firstFailure;

	public record Phase(String name, int duration, @Nullable BoolNode until, ActionNode start, ActionNode tick) {
	}

	public GoalScript(ResourceLocation file, EntityFilter filter, boolean target, int priority, EnumSet<Goal.Flag> flags, boolean interruptible, boolean pauseBrain, int cooldown,
			int frameSize, int self, int level, int targetSlot, int time, int phase, int[] state, ValueType[] stateTypes, BoolNode canStart, @Nullable BoolNode canContinue, Phase[] phases, ActionNode stop) {
		this.file = file;
		this.filter = filter;
		this.target = target;
		this.priority = priority;
		this.flags = flags;
		this.interruptible = interruptible;
		this.pauseBrain = pauseBrain;
		this.cooldown = cooldown;
		this.frameSize = frameSize;
		this.self = self;
		this.level = level;
		this.targetSlot = targetSlot;
		this.time = time;
		this.phase = phase;
		this.state = state;
		this.stateTypes = stateTypes;
		this.canStart = canStart;
		this.canContinue = canContinue;
		this.phases = phases;
		this.stop = stop;
	}

	public ResourceLocation file() {
		return file;
	}

	public boolean matches(EntityType<?> type) {
		return filter.test(type);
	}

	public int failures() {
		return failures;
	}

	@Nullable
	public String firstFailure() {
		return firstFailure;
	}

	void fail(String message) {
		if (failures++ > 0) return;
		firstFailure = message;
		Constants.LOGGER.error("UCM goal {} failed, further failures are only counted until the next reload: {}", file, message);
	}
}
