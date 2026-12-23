package com.alexander.ucm.attack;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;

public interface Chain {
	record Current(ResourceLocation attack, boolean running) {
	}

	@Nullable
	Current current();

	boolean open(String window);

	boolean coolingDown(ResourceLocation attack);
}
