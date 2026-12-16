package com.alexander.ucm.mixin;

import com.alexander.ucm.store.Behavior;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({Entity.class, Interaction.class, Player.class})
public abstract class ProjectileHittableMixin {
	@ModifyReturnValue(method = "canBeHitByProjectile", at = @At("RETURN"))
	private boolean ucm$projectileHittable(boolean original) {
		return Behavior.PROJECTILE_HITTABLE.apply((Entity) (Object) this, original);
	}
}
