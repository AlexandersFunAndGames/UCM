package com.alexander.ucm.event;

import com.alexander.ucm.Constants;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.ScriptException;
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
	private int failures;
	@Nullable
	private String firstFailure;

	public ScriptEvent(ResourceLocation file, int priority, @Nullable EntityFilter filter, @Nullable ResourceLocation key, ActionNode body, int frameSize, int self, int level, int keySlot, int flagSlot) {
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
	}

	public ResourceLocation file() {
		return file;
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

	void run(Object self, Level level, @Nullable ResourceLocation key, boolean flag, int budget) {
		if (nesting >= MAX_NESTING) {
			fail("events fired each other more than " + MAX_NESTING + " deep");
			return;
		}
		Ctx ctx = new Ctx(frameSize, budget);
		ctx.obj(this.self, self);
		ctx.obj(this.level, level);
		if (key != null) {
			ctx.obj(keySlot, key.toString());
			ctx.num(flagSlot, flag ? 1 : 0);
		}
		nesting++;
		try {
			body.run(ctx);
		} catch (ScriptException e) {
			fail(e.getMessage());
		} finally {
			nesting--;
		}
	}

	private void fail(String message) {
		if (failures++ > 0) return;
		firstFailure = message;
		Constants.LOGGER.error("UCM event {} failed, further failures are only counted until the next reload: {}", file, message);
	}
}
