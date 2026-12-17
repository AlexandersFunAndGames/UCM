package com.alexander.ucm.mixin;

import com.alexander.ucm.ai.AiMob;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Brain.class)
public abstract class BrainMixin {
	@WrapWithCondition(method = "tick", at = {
		@At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/Brain;startEachNonRunningBehavior(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V"),
		@At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/Brain;tickEachRunningBehavior(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V")
	})
	private boolean ucm$skipWhilePaused(Brain<?> brain, ServerLevel level, LivingEntity entity) {
		return !(entity instanceof AiMob mob) || mob.ucm$brainPauses() == 0;
	}
}
