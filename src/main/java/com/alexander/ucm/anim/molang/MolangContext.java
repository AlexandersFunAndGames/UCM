package com.alexander.ucm.anim.molang;

import net.minecraft.world.entity.Entity;

import java.util.Arrays;

public final class MolangContext {
	public Entity entity;
	public float partialTick;
	public float animTime;
	public float deltaTime;
	private float[] variables = new float[8];

	// NaN marks a variable nothing has assigned yet
	void clearVariables(int count) {
		if (count > variables.length) variables = new float[count];
		Arrays.fill(variables, 0, count, Float.NaN);
	}

	float[] variables() {
		return variables;
	}
}
