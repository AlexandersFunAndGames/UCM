package com.alexander.ucm.mixin;

import com.alexander.ucm.store.Behavior;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({Entity.class, LivingEntity.class, AbstractMinecart.class, Player.class})
public abstract class BlockSpeedFactorMixin {
	@ModifyReturnValue(method = "getBlockSpeedFactor", at = @At("RETURN"))
	private float ucm$blockSpeedFactor(float original) {
		return (float) Behavior.BLOCK_SPEED_FACTOR.apply((Entity) (Object) this, original);
	}
}
