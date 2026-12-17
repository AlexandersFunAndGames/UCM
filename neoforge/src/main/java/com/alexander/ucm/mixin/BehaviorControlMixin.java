package com.alexander.ucm.mixin;

import com.alexander.ucm.ai.AiEdit;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.DoNothing;
import net.minecraft.world.entity.ai.behavior.GateBehavior;
import net.minecraft.world.entity.ai.behavior.OneShot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// hooked here and not in Brain to also skip children of RunOne and gates
@Mixin({Behavior.class, OneShot.class, GateBehavior.class, DoNothing.class})
public abstract class BehaviorControlMixin {
	@Inject(method = "tryStart", at = @At("HEAD"), cancellable = true)
	private void ucm$skipRemoved(ServerLevel level, LivingEntity entity, long time, CallbackInfoReturnable<Boolean> cir) {
		if (AiEdit.removed(entity, (BehaviorControl<?>) (Object) this)) cir.setReturnValue(false);
	}
}
