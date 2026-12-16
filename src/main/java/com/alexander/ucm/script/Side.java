package com.alexander.ucm.script;

public enum Side {
	COMMON,
	CLIENT,
	SERVER;

	public boolean runsOn(Side target) {
		return this == COMMON || this == target;
	}
}
