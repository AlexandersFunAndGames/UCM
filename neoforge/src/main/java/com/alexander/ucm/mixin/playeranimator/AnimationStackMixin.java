package com.alexander.ucm.mixin.playeranimator;

import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.compat.playeranimator.OwnedStack;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.AnimationStack;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

// all of its render hooks ask one of these two first
@Mixin(value = AnimationStack.class, remap = false)
public abstract class AnimationStackMixin implements OwnedStack {
	@Unique
	private Player ucm$owner;

	@Override
	public void ucm$owner(Player player) {
		ucm$owner = player;
	}

	@ModifyReturnValue(method = "isActive", at = @At("RETURN"))
	private boolean ucm$quiet(boolean active) {
		return active && (ucm$owner == null || !ClientAnimations.overridesBody(ucm$owner));
	}

	@ModifyReturnValue(method = "getFirstPersonMode", at = @At("RETURN"))
	private FirstPersonMode ucm$firstPerson(FirstPersonMode mode) {
		return ucm$owner != null && ClientAnimations.overrides(ucm$owner) ? FirstPersonMode.NONE : mode;
	}
}
