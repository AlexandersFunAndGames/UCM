package com.alexander.ucm.mixin;

import com.alexander.ucm.store.Behavior;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.warden.Warden;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({LivingEntity.class, Warden.class})
public abstract class DisableShieldMixin {
	@ModifyReturnValue(method = "canDisableShield", at = @At("RETURN"))
	private boolean ucm$canDisableShield(boolean original) {
		return Behavior.CAN_DISABLE_SHIELD.apply((LivingEntity) (Object) this, original);
	}
}
