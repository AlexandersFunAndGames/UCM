package com.alexander.ucm.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.pathfinder.PathType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

@Mixin(Mob.class)
public interface MobAccessor {
	@Accessor("persistenceRequired")
	void ucm$setPersistenceRequired(boolean persistent);

	@Accessor("xpReward")
	int ucm$getXpReward();

	@Accessor("target")
	LivingEntity ucm$getTarget();

	@Accessor("pathfindingMalus")
	Map<PathType, Float> ucm$getPathfindingMalus();
}
