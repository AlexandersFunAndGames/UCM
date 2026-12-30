package com.alexander.ucm.event;

import com.alexander.ucm.Constants;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Failures;
import com.alexander.ucm.script.Frame;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;

public final class ScriptEvent {
	private static final int MAX_NESTING = 16;
	private static int nesting;

	private final ResourceLocation file;
	private final int priority;
	@Nullable
	private final EntityFilter filter;
	@Nullable
	private final ResourceLocation key;
	private final ActionNode body;
	private final int frameSize;
	private final int self;
	private final int level;
	private final int keySlot;
	private final int flagSlot;
	private final Trigger.Var[] numbers;
	private int failures;
	@Nullable
	private String firstFailure;

	public ScriptEvent(ResourceLocation file, Trigger trigger, int priority, @Nullable EntityFilter filter, @Nullable ResourceLocation key,
		ActionNode body, int frameSize, int self, int level, int keySlot, int flagSlot) {
		this.file = file;
		this.priority = priority;
		this.filter = filter;
		this.key = key;
		this.body = body;
		this.frameSize = frameSize;
		this.self = self;
		this.level = level;
		this.keySlot = keySlot;
		this.flagSlot = flagSlot;
		numbers = trigger.vars().stream().filter(v -> v.writable() && v.type() == ValueType.NUMBER).toArray(Trigger.Var[]::new);
	}

	public ResourceLocation file() {
		return file;
	}

	int frameSize() {
		return frameSize;
	}

	public int priority() {
		return priority;
	}

	public int failures() {
		return failures;
	}

	@Nullable
	public String firstFailure() {
		return firstFailure;
	}

	boolean matches(Entity entity) {
		return filter == null || filter.test(entity.getType());
	}

	boolean matches(@Nullable ResourceLocation key) {
		return this.key == null || this.key.equals(key);
	}

	public void run(Entity self, boolean flag, int budget) {
		run(self, self.level(), null, flag, budget);
	}

	void run(Object self, Level level, @Nullable ResourceLocation key, boolean flag, int budget) {
		Frame frame = new Frame(frameSize);
		frame.obj(this.self, self);
		frame.obj(this.level, level);
		if (key != null) frame.obj(keySlot, key.toString());
		if (flagSlot >= 0) frame.num(flagSlot, flag ? 1 : 0);
		run(frame, budget);
	}

	boolean run(Entity self, Frame frame, int budget) {
		frame.obj(this.self, self);
		frame.obj(level, self.level());
		if (numbers.length == 0) return run(frame, budget);
		double[] before = new double[numbers.length];
		for (int i = 0; i < numbers.length; i++) {
			before[i] = frame.num(numbers[i].slot());
		}
		boolean cancelled = run(frame, budget);
		for (int i = 0; i < numbers.length; i++) {
			double value = frame.num(numbers[i].slot());
			if (Double.isFinite(value)) continue;
			fail("$" + numbers[i].name() + " can't be " + value);
			frame.num(numbers[i].slot(), before[i]);
		}
		return cancelled;
	}

	private boolean run(Frame frame, int budget) {
		if (nesting >= MAX_NESTING) {
			fail("events fired each other more than " + MAX_NESTING + " deep");
			return false;
		}
		Ctx ctx = new Ctx(frame, budget);
		nesting++;
		try {
			body.run(ctx);
		} catch (ScriptException e) {
			fail(e.getMessage(), e.where(), e.detail());
		} finally {
			nesting--;
		}
		return ctx.cancelled();
	}

	private void fail(String message) {
		fail(message, new Where(file, ""), message);
	}

	private void fail(String message, Where where, String detail) {
		if (failures++ > 0) return;
		firstFailure = message;
		Constants.LOGGER.error("UCM event {} failed, further failures are only counted until the next reload: {}", file, message);
		Failures.report(where, detail);
	}
}
