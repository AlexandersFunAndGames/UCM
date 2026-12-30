package com.alexander.ucm.ai;

import com.alexander.ucm.Constants;
import com.alexander.ucm.event.EntityFilter;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.Failures;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.schedule.Activity;
import org.slf4j.helpers.MessageFormatter;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

public final class GoalScript {
	final ResourceLocation file;
	final JsonElement json;
	final EntityFilter filter;
	final boolean target;
	@Nullable
	final Activity activity;
	final int priority;
	final EnumSet<Goal.Flag> flags;
	final boolean replaceable;
	final boolean pauseBrain;
	final int cooldown;
	// gives seconds, not ticks
	@Nullable
	final NumberNode cooldownBlock;
	final int frameSize;
	final int self;
	final int level;
	final int targetSlot;
	final int time;
	final int phase;
	final int interrupted;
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
	private final Set<EntityType<?>> warned = Collections.newSetFromMap(new IdentityHashMap<>());
	private final List<LoadError> warnings;

	public record Phase(String name, int duration, boolean windup, @Nullable BoolNode until, ActionNode start, ActionNode tick,
		List<ResourceLocation> animations, List<ResourceLocation> ownAnimations) {
	}

	public GoalScript(ResourceLocation file, JsonElement json, EntityFilter filter, boolean target, @Nullable Activity activity, int priority,
			EnumSet<Goal.Flag> flags, boolean replaceable, boolean pauseBrain, int cooldown, @Nullable NumberNode cooldownBlock,
			int frameSize, int self, int level, int targetSlot, int time, int phase, int interrupted, int[] state, ValueType[] stateTypes,
			BoolNode canStart, @Nullable BoolNode canContinue, Phase[] phases, ActionNode stop, List<LoadError> warnings) {
		this.file = file;
		this.json = json;
		this.filter = filter;
		this.target = target;
		this.activity = activity;
		this.priority = priority;
		this.flags = flags;
		this.replaceable = replaceable;
		this.pauseBrain = pauseBrain;
		this.cooldown = cooldown;
		this.cooldownBlock = cooldownBlock;
		this.frameSize = frameSize;
		this.self = self;
		this.level = level;
		this.targetSlot = targetSlot;
		this.time = time;
		this.phase = phase;
		this.interrupted = interrupted;
		this.state = state;
		this.stateTypes = stateTypes;
		this.canStart = canStart;
		this.canContinue = canContinue;
		this.phases = phases;
		this.stop = stop;
		this.warnings = warnings;
	}

	public ResourceLocation file() {
		return file;
	}

	public List<Phase> phases() {
		return List.of(phases);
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

	void warn(Mob mob, String message) {
		if (!warned.add(mob.getType())) return;
		ResourceLocation type = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
		String text = MessageFormatter.arrayFormat(message, new Object[]{activity.getName(), type}).getMessage();
		Constants.LOGGER.warn("UCM goal {} {}", file, text);
		warnings.add(new LoadError(file, "", text));
	}

	void fail(ScriptException e) {
		if (failures++ > 0) return;
		firstFailure = e.getMessage();
		Constants.LOGGER.error("UCM goal {} failed, further failures are only counted until the next reload: {}", file, firstFailure);
		Failures.report(e.where(), e.detail());
	}
}
