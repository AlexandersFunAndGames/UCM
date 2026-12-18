package com.alexander.ucm.neoforge.compat;

import net.bettercombat.logic.WeaponRegistry;
import net.minecraft.world.item.ItemStack;

public final class BetterCombat {
	public static boolean has(ItemStack stack) {
		return WeaponRegistry.getAttributes(stack) != null;
	}

	private BetterCombat() {
	}
}
