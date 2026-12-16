package com.alexander.ucm.event;

import com.alexander.ucm.script.ValueType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

public final class Trigger {
	private final ValueType self;
	@Nullable
	private final String flag;
	private EventIndex events = new EventIndex(List.of());

	public Trigger(ValueType self) {
		this(self, null);
	}

	public Trigger(ValueType self, @Nullable String flag) {
		this.self = self;
		this.flag = flag;
	}

	public ValueType self() {
		return self;
	}

	@Nullable
	public String flag() {
		return flag;
	}

	public EventIndex events() {
		return events;
	}

	public void use(EventIndex events) {
		this.events = events;
	}

	public void fire(Entity entity, int budget) {
		events.fire(entity, budget);
	}

	public void fire(Entity entity, ResourceLocation key, boolean flag, int budget) {
		events.fire(entity, key, flag, budget);
	}

	public void fire(Level level, ResourceLocation key, boolean flag, int budget) {
		events.fire(level, key, flag, budget);
	}
}
