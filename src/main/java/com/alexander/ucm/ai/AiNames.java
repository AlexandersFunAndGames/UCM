package com.alexander.ucm.ai;

import com.alexander.ucm.Constants;
import com.alexander.ucm.data.Scripts;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

// priorities in the order of the mobs that have the goal
public record AiNames(List<String> goals, List<String> behaviors, Map<String, List<Integer>> priorities) {
	private static final int MAX_MOBS = 32;

	public static AiNames of(ServerLevel level, List<String> entities) {
		Set<String> behaviors = new TreeSet<>();
		Map<String, Set<Integer>> goals = new TreeMap<>();
		entities.stream().flatMap(AiNames::types).distinct().filter(DefaultAttributes::hasSupplier).limit(MAX_MOBS).forEach(type -> {
			if (!(create(type, level) instanceof Mob mob)) return;
			// UCM's own only get added once a mob is in the world
			for (GoalScript script : Scripts.current().goals(type)) {
				if (script.activity == null) goals.computeIfAbsent(script.file().toString(), name -> new LinkedHashSet<>()).add(script.priority);
			}
			Stream.of(mob.goalSelector, mob.targetSelector).flatMap(selector -> selector.getAvailableGoals().stream())
				.forEach(wrapped -> goals.computeIfAbsent(AiEdit.name(wrapped.getGoal()), name -> new LinkedHashSet<>()).add(wrapped.getPriority()));
			for (AiEdit.Listed listed : AiEdit.behaviors(mob)) {
				String name = AiEdit.name(listed.behavior());
				behaviors.add(name);
				behaviors.add(listed.activity().getName() + "/" + name);
			}
		});
		Map<String, List<Integer>> priorities = new HashMap<>();
		goals.forEach((name, found) -> priorities.put(name, List.copyOf(found)));
		return new AiNames(List.copyOf(goals.keySet()), List.copyOf(behaviors), priorities);
	}

	private static Stream<EntityType<?>> types(String entity) {
		boolean tag = entity.startsWith("#");
		ResourceLocation id = ResourceLocation.tryParse(tag ? entity.substring(1) : entity);
		if (id == null) return Stream.empty();
		if (!tag) return BuiltInRegistries.ENTITY_TYPE.getOptional(id).stream();
		return BuiltInRegistries.ENTITY_TYPE.getTag(TagKey.create(Registries.ENTITY_TYPE, id)).stream().flatMap(HolderSet::stream).map(Holder::value);
	}

	@Nullable
	private static Entity create(EntityType<?> type, ServerLevel level) {
		try {
			return type.create(level);
		} catch (RuntimeException e) {
			Constants.LOGGER.warn("Couldn't create a {} to read its goals", EntityType.getKey(type), e);
			return null;
		}
	}
}
