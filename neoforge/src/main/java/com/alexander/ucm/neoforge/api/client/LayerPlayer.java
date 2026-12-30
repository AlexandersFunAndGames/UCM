package com.alexander.ucm.neoforge.api.client;

import javax.annotation.Nullable;

/** Plays one layer of an addon's type. */
@FunctionalInterface
public interface LayerPlayer {
	/** Called when the layer's time comes. A held effect's Runnable runs once, when it stops or the world is left.
	 * A one shot's runs once when the world is left or 256 newer ones wait, so return null if there is nothing to clean up. */
	@Nullable
	Runnable play(Playing playing);
}
