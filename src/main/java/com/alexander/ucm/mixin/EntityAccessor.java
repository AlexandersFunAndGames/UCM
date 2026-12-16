package com.alexander.ucm.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Entity.class)
public interface EntityAccessor {
	@Invoker("getBlockSpeedFactor")
	float ucm$getBlockSpeedFactor();

	@Invoker("getBlockJumpFactor")
	float ucm$getBlockJumpFactor();
}
