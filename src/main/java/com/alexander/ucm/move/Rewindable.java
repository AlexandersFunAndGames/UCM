package com.alexander.ucm.move;

import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

public interface Rewindable {
	@Nullable
	Vec3 ucm$was(int ticks);

	void ucm$forgetPast();
}
