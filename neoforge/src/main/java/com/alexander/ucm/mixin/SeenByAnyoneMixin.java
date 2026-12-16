package com.alexander.ucm.mixin;

import com.alexander.ucm.store.Behavior;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({LivingEntity.class, ArmorStand.class})
public abstract class SeenByAnyoneMixin {
	@ModifyReturnValue(method = "canBeSeenByAnyone", at = @At("RETURN"))
	private boolean ucm$seenByAnyone(boolean original) {
		return Behavior.SEEN_BY_ANYONE.apply((LivingEntity) (Object) this, original);
	}
}
