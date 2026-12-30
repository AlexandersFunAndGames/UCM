package com.alexander.ucm.mixin.player_animation_library;

import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.zigythebird.playeranim.animation.PlayerAnimManager;
import com.zigythebird.playeranimcore.animation.layered.AnimationStack;
import com.zigythebird.playeranimcore.api.firstPerson.FirstPersonMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// all of its render hooks ask one of these two first
@Mixin(value = AnimationStack.class, remap = false)
public abstract class AnimationStackMixin {
	@ModifyReturnValue(method = "isActive", at = @At("RETURN"))
	private boolean ucm$quiet(boolean active) {
		return active && !((Object) this instanceof PlayerAnimManager manager && ClientAnimations.overridesBody(manager.getPlayer()));
	}

	@ModifyReturnValue(method = "getFirstPersonMode", at = @At("RETURN"))
	private FirstPersonMode ucm$firstPerson(FirstPersonMode mode) {
		return (Object) this instanceof PlayerAnimManager manager && ClientAnimations.overrides(manager.getPlayer()) ? FirstPersonMode.NONE : mode;
	}
}
