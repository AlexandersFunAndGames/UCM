package com.alexander.ucm.mixin.player_animation_library;

import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.zigythebird.playeranim.animation.PlayerAnimManager;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = PlayerAnimManager.class, remap = false)
public abstract class PlayerAnimManagerMixin {
	@Shadow
	@Final
	private AbstractClientPlayer player;

	// the hand pass stays canceled while this is 1, whatever the mode says
	@ModifyReturnValue(method = "getFirstPersonTransitionProgress", at = @At("RETURN"))
	private float ucm$quiet(float progress) {
		return ClientAnimations.overrides(player) ? 0 : progress;
	}
}
