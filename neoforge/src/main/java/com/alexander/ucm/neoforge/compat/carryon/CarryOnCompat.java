package com.alexander.ucm.neoforge.compat.carryon;

import com.alexander.ucm.neoforge.api.AttackBlocker;
import tschipp.carryon.CarryOnCommon;

public final class CarryOnCompat {
	public static void register() {
		// false while carrying, unless hitWhileCarrying is on
		AttackBlocker.register(player -> !CarryOnCommon.onAttackedByPlayer(player));
	}

	private CarryOnCompat() {
	}
}
