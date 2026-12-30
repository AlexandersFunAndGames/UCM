package com.alexander.ucm.neoforge.compat.firstperson;

import dev.tr7zw.firstperson.api.FirstPersonAPI;

public final class FirstPersonModCompat {
	public static boolean on() {
		return FirstPersonAPI.isEnabled();
	}

	private FirstPersonModCompat() {
	}
}
