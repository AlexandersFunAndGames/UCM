package com.alexander.ucm.neoforge.compat.parcool;

import com.alexander.ucm.neoforge.api.AttackBlocker;
import com.alrex.parcool.api.action.ActionEntry;
import com.alrex.parcool.api.action.ContinuableAction;
import com.alrex.parcool.common.Parkourability;
import com.alrex.parcool.common.action.ParCoolActions;
import com.alrex.parcool.common.item.misc.GrapplingHookItem;
import net.minecraft.world.entity.player.Player;

import java.util.List;

public final class ParCoolCompat {
	private static final List<ActionEntry<? extends ContinuableAction>> BUSY = List.of(
			ParCoolActions.HANG_ON, ParCoolActions.HANG_DOWN, ParCoolActions.HIDE_IN_BLOCK, ParCoolActions.RIDE_ZIPLINE, ParCoolActions.SLIDE_DOWN);

	public static void register() {
		// the same cases ParCool cancels the attack key in, it only does that on the client
		AttackBlocker.register(player -> player.isLocalPlayer() && (GrapplingHookItem.isHeld(player) || busy(player)));
	}

	private static boolean busy(Player player) {
		for (ActionEntry<? extends ContinuableAction> action : BUSY) {
			if (Parkourability.get(player).get(action).isDoing()) return true;
		}
		return false;
	}

	private ParCoolCompat() {
	}
}
