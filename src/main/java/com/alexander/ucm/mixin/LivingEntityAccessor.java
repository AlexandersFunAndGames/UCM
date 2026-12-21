package com.alexander.ucm.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LivingEntity.class)
public interface LivingEntityAccessor {
	@Invoker("getBaseExperienceReward")
	int ucm$getBaseExperienceReward();

	@Invoker("isAffectedByFluids")
	boolean ucm$isAffectedByFluids();

	@Invoker("isImmobile")
	boolean ucm$isImmobile();

	@Invoker("getSoundVolume")
	float ucm$getSoundVolume();

	@Accessor("lastHurt")
	float ucm$getLastHurt();

	@Accessor("attackStrengthTicker")
	int ucm$getAttackStrengthTicker();

	@Accessor("attackStrengthTicker")
	void ucm$setAttackStrengthTicker(int ticker);
}
