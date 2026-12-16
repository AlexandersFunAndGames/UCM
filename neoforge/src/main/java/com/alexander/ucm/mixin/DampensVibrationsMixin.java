package com.alexander.ucm.mixin;

import com.alexander.ucm.store.Behavior;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.warden.Warden;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({Entity.class, ItemEntity.class, Warden.class})
public abstract class DampensVibrationsMixin {
	@ModifyReturnValue(method = "dampensVibrations", at = @At("RETURN"))
	private boolean ucm$dampensVibrations(boolean original) {
		return Behavior.DAMPENS_VIBRATIONS.apply((Entity) (Object) this, original);
	}
}
