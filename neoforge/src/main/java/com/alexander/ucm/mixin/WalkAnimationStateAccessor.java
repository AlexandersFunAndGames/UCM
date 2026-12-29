package com.alexander.ucm.mixin;

import net.minecraft.world.entity.WalkAnimationState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(WalkAnimationState.class)
public interface WalkAnimationStateAccessor {
	@Accessor("speedOld")
	void ucm$setSpeedOld(float speed);

	@Accessor("position")
	void ucm$setPosition(float position);
}
