package com.alexander.ucm.mixin;

import com.alexander.ucm.store.Behavior;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.vehicle.Boat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({Entity.class, Shulker.class, Boat.class})
public abstract class SolidMixin {
	@ModifyReturnValue(method = "canBeCollidedWith", at = @At("RETURN"))
	private boolean ucm$solid(boolean original) {
		return Behavior.SOLID.apply((Entity) (Object) this, original);
	}
}
