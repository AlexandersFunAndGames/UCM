package com.alexander.ucm.mixin;

import com.alexander.ucm.store.Behavior;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({Entity.class, Projectile.class})
public abstract class PickRadiusMixin {
	@ModifyReturnValue(method = "getPickRadius", at = @At("RETURN"))
	private float ucm$pickRadius(float original) {
		return (float) Behavior.PICK_RADIUS.apply((Entity) (Object) this, original);
	}
}
