package com.alexander.ucm.move;

public interface Stunnable {
	// game time on the entity's own side
	long ucm$stunnedUntil();

	void ucm$setStunnedUntil(long until);
}
