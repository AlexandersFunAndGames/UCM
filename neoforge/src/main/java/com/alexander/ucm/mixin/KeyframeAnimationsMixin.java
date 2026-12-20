package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.anim.RecordedAnimations;
import com.alexander.ucm.neoforge.client.anim.RecordedCopies;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyframeAnimations.class)
public abstract class KeyframeAnimationsMixin {
	@Inject(method = "animate", at = @At("HEAD"), cancellable = true)
	private static void ucm$skipCopied(HierarchicalModel<?> model, AnimationDefinition definition, long time, float scale,
		Vector3f cache, CallbackInfo ci) {
		if (RecordedCopies.skips(definition, time)) ci.cancel();
		else RecordedAnimations.animated(definition, scale);
	}
}
