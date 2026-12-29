package com.alexander.ucm.anim.molang;

import com.google.common.collect.MapMaker;
import net.minecraft.world.entity.Entity;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

public final class MolangContext {
	private static final Map<String, Integer> GLOBAL_SLOTS = new HashMap<>();
	private static final Map<Entity, float[]> GLOBALS = new MapMaker().weakKeys().makeMap();
	private static final float[] NONE = new float[0];

	public Entity entity;
	public float partialTick;
	public float animTime;
	public float deltaTime;
	// what the play passed, v. reads these before the entity's variables
	public Map<String, Float> values = Map.of();
	// what the editor tries instead of what a query would read, by name without the q.
	public Map<String, Float> tests = Map.of();
	private float[] variables = new float[8];
	private float[] globals = NONE;
	private float[] loose = NONE;

	static int globalSlot(String name) {
		synchronized (GLOBAL_SLOTS) {
			return GLOBAL_SLOTS.computeIfAbsent(name, key -> GLOBAL_SLOTS.size());
		}
	}

	// NaN marks a variable nothing has assigned yet
	void clearVariables(int count) {
		if (count > variables.length) variables = new float[count];
		Arrays.fill(variables, 0, count, Float.NaN);
	}

	void bindGlobals(int count) {
		if (entity == null) {
			// nobody to keep them for, but particles come through here a lot
			if (count > loose.length) loose = new float[count];
			Arrays.fill(loose, 0, count, Float.NaN);
			globals = loose;
			return;
		}
		globals = GLOBALS.getOrDefault(entity, NONE);
		if (count <= globals.length) return;
		float[] grown = Arrays.copyOf(globals, count);
		Arrays.fill(grown, globals.length, count, Float.NaN);
		globals = grown;
		GLOBALS.put(entity, grown);
	}

	float[] variables() {
		return variables;
	}

	float[] globals() {
		return globals;
	}
}
