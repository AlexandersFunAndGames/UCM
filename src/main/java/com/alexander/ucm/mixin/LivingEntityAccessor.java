package com.alexander.ucm.mixin;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LivingEntity.class)
public interface LivingEntityAccessor {
	@Accessor("DATA_LIVING_ENTITY_FLAGS")
	static EntityDataAccessor<Byte> ucm$flags() {
		throw new AssertionError();
	}

	@Invoker("getBaseExperienceReward")
	int ucm$getBaseExperienceReward();

	@Invoker("isAffectedByFluids")
	boolean ucm$isAffectedByFluids();

	@Invoker("isImmobile")
	boolean ucm$isImmobile();

	@Invoker("getSoundVolume")
	float ucm$getSoundVolume();

	@Invoker("getLastHandItem")
	ItemStack ucm$getLastHandItem(EquipmentSlot slot);

	@Accessor("lastHurt")
	float ucm$getLastHurt();

	@Accessor("attackStrengthTicker")
	int ucm$getAttackStrengthTicker();

	@Accessor("attackStrengthTicker")
	void ucm$setAttackStrengthTicker(int ticker);
}
