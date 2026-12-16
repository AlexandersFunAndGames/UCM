package com.alexander.ucm.mixin;

import com.alexander.ucm.store.Behavior;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({Entity.class, FallingBlockEntity.class})
public abstract class DisplayFireMixin {
	@ModifyReturnValue(method = "displayFireAnimation", at = @At("RETURN"))
	private boolean ucm$displayFire(boolean original) {
		return Behavior.DISPLAY_FIRE.apply((Entity) (Object) this, original);
	}
}
