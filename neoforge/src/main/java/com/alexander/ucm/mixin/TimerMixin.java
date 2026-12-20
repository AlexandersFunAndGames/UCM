package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.anim.MobInputs;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(DeltaTracker.Timer.class)
public abstract class TimerMixin {
	// citadel's models read the delta ticks where other models read the partial tick
	@ModifyReturnValue(method = {"getGameTimeDeltaPartialTick", "getGameTimeDeltaTicks"}, at = @At("RETURN"))
	private float ucm$recordedTick(float ticks) {
		return Float.isNaN(MobInputs.partialTick) ? ticks : MobInputs.partialTick;
	}
}
