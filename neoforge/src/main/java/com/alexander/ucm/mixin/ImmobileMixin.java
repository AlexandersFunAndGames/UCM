package com.alexander.ucm.mixin;

import com.alexander.ucm.move.Hits;
import com.alexander.ucm.store.Behavior;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({LivingEntity.class, Llama.class, AbstractHorse.class, Fox.class, Ravager.class, Player.class})
public abstract class ImmobileMixin {
	@ModifyReturnValue(method = "isImmobile", at = @At("RETURN"))
	private boolean ucm$immobile(boolean original) {
		LivingEntity entity = (LivingEntity) (Object) this;
		return Behavior.IMMOBILE.apply(entity, original) || entity instanceof Mob && Hits.stunned(entity);
	}
}
