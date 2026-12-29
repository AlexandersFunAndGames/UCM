package com.alexander.ucm.event;

import com.alexander.ucm.script.Frame;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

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
		for (ScriptEvent event : matching(entity)) {
			if (event.matches(key)) event.run(entity, entity.level(), key, flag, budget);
		}
	}

	@Nullable
	public Frame frame(Entity entity) {
		if (events.isEmpty()) return null;
		ScriptEvent[] matching = matching(entity);
		if (matching.length == 0) return null;
		int size = 0;
		for (ScriptEvent event : matching) {
			size = Math.max(size, event.frameSize());
		}
		return new Frame(size);
	}

	public boolean fire(Entity entity, Frame frame, int budget) {
		for (ScriptEvent event : matching(entity)) {
			if (event.run(entity, frame, budget)) return true;
		}
		return false;
	}

	private ScriptEvent[] matching(Entity entity) {
		ScriptEvent[] matching = byType.get(entity.getType());
		if (matching == null) {
			List<ScriptEvent> found = new ArrayList<>();
			for (ScriptEvent event : events) {
				if (event.matches(entity)) found.add(event);
			}
			matching = found.toArray(ScriptEvent[]::new);
			byType.put(entity.getType(), matching);
		}
		return matching;
	}

	public void fire(MinecraftServer server, ResourceLocation key, boolean flag, int budget) {
		for (ScriptEvent event : events) {
			if (event.matches(key)) event.run(server, server.overworld(), key, flag, budget);
		}
	}
}
