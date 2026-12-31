package com.alexander.ucm.move;

public interface Combatant {
	// game time of the last hit given or taken, 0 for never
	long ucm$foughtAt();

	void ucm$setFoughtAt(long time);
}
