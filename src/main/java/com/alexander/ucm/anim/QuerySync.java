package com.alexander.ucm.anim;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.platform.PlatformHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class QuerySync {
	// what everyone who sees the entity has, also after its animations ended
	private static final Map<Entity, Map<ResourceLocation, Float>> SENT = new HashMap<>();

	static void read(Playing playing, Set<CustomQuery> into) {
		Map<ResourceLocation, List<CustomQuery>> byAnimation = Scripts.current().animationQueries();
		into.addAll(byAnimation.getOrDefault(playing.animation().id(), List.of()));
		if (playing.firstPerson() != null) into.addAll(byAnimation.getOrDefault(playing.firstPerson(), List.of()));
	}

	public static void play(LivingEntity entity, Playing playing) {
		Set<CustomQuery> read = new HashSet<>();
		read(playing, read);
		send(entity, read);
	}

	static void send(LivingEntity entity, Set<CustomQuery> read) {
		if (read.isEmpty()) return;
		Map<ResourceLocation, Float> changed = new HashMap<>();
		for (CustomQuery query : read) {
			float value = query.work(entity);
			Float before = sent(entity).get(query.id());
			if (before == null || before != value) changed.put(query.id(), value);
		}
		// a query's blocks can remove the entity, nothing would forget it again
		if (changed.isEmpty() || entity.isRemoved()) return;
		SENT.computeIfAbsent(entity, e -> new HashMap<>()).putAll(changed);
		PlatformHelper.getInstance().sendQueries(entity, changed);
	}

	public static Map<ResourceLocation, Float> sent(Entity entity) {
		return SENT.getOrDefault(entity, Map.of());
	}

	static void forget(Entity entity) {
		SENT.remove(entity);
	}

	// after a reload every value goes out again
	public static void clear() {
		SENT.clear();
	}

	private QuerySync() {
	}
}
