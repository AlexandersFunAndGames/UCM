package com.alexander.ucm.mixin.irons_artifice;

import com.alexander.ucm.neoforge.compat.irons_artifice.GunModels;
import io.redspace.irons_artifice.item.GunItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;

@Mixin(value = GunItem.class, remap = false)
public abstract class GunItemMixin {
	@Inject(method = "gunIdleHandler", at = @At("HEAD"), cancellable = true)
	private void ucm$idle(AnimationState<GunItem> state, CallbackInfoReturnable<PlayState> cir) {
		if (GunModels.idle(state)) cir.setReturnValue(PlayState.CONTINUE);
	}
}
