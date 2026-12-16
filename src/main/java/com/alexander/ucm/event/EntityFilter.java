package com.alexander.ucm.event;

import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;

import java.util.List;
import java.util.Set;

public record EntityFilter(Set<EntityType<?>> types, List<TagKey<EntityType<?>>> tags) {
	public boolean test(EntityType<?> type) {
		if (types.contains(type)) return true;
		for (TagKey<EntityType<?>> tag : tags) {
			if (type.is(tag)) return true;
		}
		return false;
	}
}
