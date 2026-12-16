package com.alexander.ucm.mixin;

import com.alexander.ucm.store.Behavior;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({LivingEntity.class, Axolotl.class, Player.class})
public abstract class SeenAsEnemyMixin {
	@ModifyReturnValue(method = "canBeSeenAsEnemy", at = @At("RETURN"))
	private boolean ucm$seenAsEnemy(boolean original) {
		return Behavior.SEEN_AS_ENEMY.apply((LivingEntity) (Object) this, original);
	}
}
