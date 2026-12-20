package com.alexander.ucm.mixin;

import net.minecraft.world.entity.AnimationState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AnimationState.class)
public interface AnimationStateAccessor {
	@Accessor("lastTime")
	long ucm$getLastTime();

	@Accessor("lastTime")
	void ucm$setLastTime(long time);

	@Accessor("accumulatedTime")
	long ucm$getAccumulatedTime();

	@Accessor("accumulatedTime")
	void ucm$setAccumulatedTime(long time);
}
