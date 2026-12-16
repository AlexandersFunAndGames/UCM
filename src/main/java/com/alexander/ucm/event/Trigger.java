package com.alexander.ucm.event;

import com.alexander.ucm.script.ValueType;
import net.minecraft.world.entity.Entity;

import java.util.List;

public final class Trigger {
	private final ValueType self;
	private EventIndex events = new EventIndex(List.of());

	public Trigger(ValueType self) {
		this.self = self;
	}

	public ValueType self() {
		return self;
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
}
