package com.alexander.ucm.event;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class EventIndex {
	private final List<ScriptEvent> events;
	private final Map<EntityType<?>, ScriptEvent[]> byType = new IdentityHashMap<>();

	public EventIndex(List<ScriptEvent> events) {
		List<ScriptEvent> sorted = new ArrayList<>(events);
		sorted.sort(Comparator.comparingInt(ScriptEvent::priority).reversed().thenComparing(ScriptEvent::file));
		this.events = List.copyOf(sorted);
	}

	public List<ScriptEvent> all() {
		return events;
	}

	public void fire(Entity entity, int budget) {
		fire(entity, null, false, budget);
	}

	public void fire(Entity entity, @Nullable ResourceLocation key, boolean flag, int budget) {
		if (events.isEmpty()) return;
		ScriptEvent[] matching = byType.get(entity.getType());
		if (matching == null) {
			List<ScriptEvent> found = new ArrayList<>();
			for (ScriptEvent event : events) {
				if (event.matches(entity)) found.add(event);
			}
			matching = found.toArray(ScriptEvent[]::new);
			byType.put(entity.getType(), matching);
		}
		for (ScriptEvent event : matching) {
			if (event.matches(key)) event.run(entity, entity.level(), key, flag, budget);
		}
	}

	public void fire(Level level, ResourceLocation key, boolean flag, int budget) {
		for (ScriptEvent event : events) {
			if (event.matches(key)) event.run(level, level, key, flag, budget);
		}
	}
}
