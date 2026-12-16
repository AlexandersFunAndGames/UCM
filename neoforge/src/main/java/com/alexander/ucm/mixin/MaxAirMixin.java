package com.alexander.ucm.mixin;

import com.alexander.ucm.store.Behavior;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Dolphin;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({Entity.class, Dolphin.class, Axolotl.class})
public abstract class MaxAirMixin {
	@ModifyReturnValue(method = "getMaxAirSupply", at = @At("RETURN"))
	private int ucm$maxAir(int original) {
		return (int) Behavior.MAX_AIR.apply((Entity) (Object) this, original);
	}
}
