package com.alexander.ucm.neoforge.compat.playeranimator;

import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;

public final class PlayerAnimatorCompat {
	public static void register() {
		// a stack doesn't know whose it is
		PlayerAnimationAccess.REGISTER_ANIMATION_EVENT.register((player, stack) -> ((OwnedStack) stack).ucm$owner(player));
	}

	private PlayerAnimatorCompat() {
	}
}
