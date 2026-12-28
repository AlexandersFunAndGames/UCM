package com.alexander.ucm.ai;

import com.alexander.ucm.Constants;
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
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

public record AiNames(List<String> goals, List<String> behaviors) {
	private static final int MAX_MOBS = 32;

	public static AiNames of(ServerLevel level, List<String> entities) {
		Set<String> goals = new TreeSet<>(), behaviors = new TreeSet<>();
		entities.stream().flatMap(AiNames::types).distinct().filter(DefaultAttributes::hasSupplier).limit(MAX_MOBS).forEach(type -> {
			if (!(create(type, level) instanceof Mob mob)) return;
			Stream.of(mob.goalSelector, mob.targetSelector).flatMap(selector -> selector.getAvailableGoals().stream())
				.forEach(wrapped -> goals.add(AiEdit.name(wrapped.getGoal())));
			for (AiEdit.Listed listed : AiEdit.behaviors(mob)) {
				String name = AiEdit.name(listed.behavior());
				behaviors.add(name);
				behaviors.add(listed.activity().getName() + "/" + name);
			}
		});
		return new AiNames(List.copyOf(goals), List.copyOf(behaviors));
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
