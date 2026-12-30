package com.alexander.ucm.neoforge.compat.combat_roll;

import com.alexander.ucm.neoforge.api.AttackBlocker;
import net.combat_roll.internals.RollingEntity;

public final class CombatRollCompat {
	public static void register() {
		// only the local player rolls, the server always says no here
		AttackBlocker.register(player -> player instanceof RollingEntity rolling && rolling.getRollManager().isRolling());
	}

	private CombatRollCompat() {
	}
}
