package com.alexander.ucm.neoforge.api.client;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/** One layer of a playing effect. */
public interface Playing {
	/** What your LayerType returned. */
	Object data();

	/** Null when the effect plays at a place. */
	@Nullable
	Entity entity();

	Vec3 position();

	/** Who caused it. */
	@Nullable
	Entity source();

	boolean held();

	/** Seconds since the layer's time, more than 0 for a player who came into view late. */
	float since();

	/** One of the effect's values as it is now, 0 when the effect has no such value. */
	float value(String name);
}
