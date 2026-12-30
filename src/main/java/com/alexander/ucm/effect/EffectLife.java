package com.alexander.ucm.effect;

import com.alexander.ucm.anim.AnimationValues;
import com.alexander.ucm.anim.molang.FormulaNumber;
import com.alexander.ucm.anim.molang.FormulaNumber.Three;
import com.alexander.ucm.anim.molang.MolangContext;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

// the values of one running effect
public final class EffectLife {
	static final Set<String> BUILT_IN = Set.of("age", "random_1", "random_2", "random_3", "random_4");

	private final MolangContext context = new MolangContext();

	public EffectLife(EffectFile file, Map<String, Float> passed, RandomSource random) {
		context.values = new HashMap<>();
		pass(file, passed);
		for (int i = 1; i <= 4; i++) context.values.put("random_" + i, random.nextFloat());
		age(0);
	}

	// values that aren't passed go back to their defaults
	public void pass(EffectFile file, Map<String, Float> passed) {
		context.values.putAll(AnimationValues.numbers(file.values().defaults()));
		passed.forEach(context.values::replace);
	}

	public void age(int ticks) {
		context.values.put("age", ticks / 20F);
	}

	// 0 when the effect has no such value
	public float value(String name) {
		return context.values.getOrDefault(name, 0F);
	}

	// null when the effect has no dir values
	@Nullable
	public Vec3 direction() {
		return vector("dir");
	}

	// same for the normal values
	@Nullable
	public Vec3 normal() {
		return vector("normal");
	}

	@Nullable
	private Vec3 vector(String name) {
		Float x = context.values.get(name + "_x"), y = context.values.get(name + "_y"), z = context.values.get(name + "_z");
		return x == null || y == null || z == null ? null : new Vec3(x, y, z);
	}

	public float get(FormulaNumber number) {
		return number.get(context);
	}

	public Vec3 get(Three three) {
		return new Vec3(get(three.x()), get(three.y()), get(three.z()));
	}
}
