package com.alexander.ucm.mixin;

import com.alexander.ucm.store.Behavior;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.warden.Warden;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({Entity.class, ArmorStand.class, Warden.class})
public abstract class IgnoreExplosionMixin {
	@ModifyReturnValue(method = "ignoreExplosion", at = @At("RETURN"))
	private boolean ucm$ignoresExplosions(boolean original) {
		return Behavior.IGNORES_EXPLOSIONS.apply((Entity) (Object) this, original);
	}
}
