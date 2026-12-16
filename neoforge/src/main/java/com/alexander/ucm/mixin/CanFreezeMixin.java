package com.alexander.ucm.mixin;

import com.alexander.ucm.store.Behavior;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Skeleton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({Entity.class, LivingEntity.class, Skeleton.class})
public abstract class CanFreezeMixin {
	@ModifyReturnValue(method = "canFreeze", at = @At("RETURN"))
	private boolean ucm$canFreeze(boolean original) {
		return Behavior.CAN_FREEZE.apply((Entity) (Object) this, original);
	}
}
