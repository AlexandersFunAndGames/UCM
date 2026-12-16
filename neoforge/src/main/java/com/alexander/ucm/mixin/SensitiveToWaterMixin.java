package com.alexander.ucm.mixin;

import com.alexander.ucm.store.Behavior;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Strider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({LivingEntity.class, SnowGolem.class, Blaze.class, Strider.class, EnderMan.class})
public abstract class SensitiveToWaterMixin {
	@ModifyReturnValue(method = "isSensitiveToWater", at = @At("RETURN"))
	private boolean ucm$hurtByWater(boolean original) {
		return Behavior.HURT_BY_WATER.apply((LivingEntity) (Object) this, original);
	}
}
