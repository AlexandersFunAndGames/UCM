package com.alexander.ucm.event;

import com.alexander.ucm.Constants;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.ScriptException;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

import javax.annotation.Nullable;

public final class ScriptEvent {
	private final ResourceLocation file;
	private final int priority;
	@Nullable
	private final EntityFilter filter;
	private final ActionNode body;
	private final int frameSize;
	private final int self;
	private final int level;
	private int failures;

	public ScriptEvent(ResourceLocation file, int priority, @Nullable EntityFilter filter, ActionNode body, int frameSize, int self, int level) {
		this.file = file;
		this.priority = priority;
		this.filter = filter;
		this.body = body;
		this.frameSize = frameSize;
		this.self = self;
		this.level = level;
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

	boolean matches(Entity entity) {
		return filter == null || filter.test(entity.getType());
	}

	void run(Entity entity, int budget) {
		Ctx ctx = new Ctx(frameSize, budget);
		ctx.obj(self, entity);
		ctx.obj(level, entity.level());
		try {
			body.run(ctx);
		} catch (ScriptException e) {
			if (failures++ == 0) Constants.LOGGER.error("UCM event {} failed, further failures are only counted until the next reload: {}", file, e.getMessage());
		}
	}
}
