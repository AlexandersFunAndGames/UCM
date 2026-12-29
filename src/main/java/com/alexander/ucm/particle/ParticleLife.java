package com.alexander.ucm.particle;

import com.alexander.ucm.anim.AnimationValues;
import com.alexander.ucm.anim.molang.MolangContext;
import com.alexander.ucm.anim.molang.FormulaNumber;
import com.alexander.ucm.anim.molang.FormulaNumber.Three;
import com.alexander.ucm.script.CustomParticle;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

// the numbers of one particle while it lives
public final class ParticleLife {
	public static final double HIT = 1.0E-5;
	static final Set<String> BUILT_IN = Set.of("age", "life", "random_1", "random_2", "random_3", "random_4");

	// null when the file has only numbers
	@Nullable
	private final MolangContext context;
	private final int ticks;
	private float life;

	public ParticleLife(ParticleFile file, Map<String, Float> passed, RandomSource random) {
		context = file.formulas() ? new MolangContext() : null;
		if (context != null) {
			context.values = new HashMap<>(AnimationValues.numbers(file.values().defaults()));
			passed.forEach(context.values::replace);
			for (int i = 1; i <= 4; i++) context.values.put("random_" + i, random.nextFloat());
			context.values.put("age", 0F);
			context.values.put("life", 0F);
		}
		float seconds = get(file.lifetime()) + (random.nextFloat() * 2 - 1) * get(file.lifetimeSpread());
		ticks = Math.round(Mth.clamp(seconds, 0, CustomParticle.MAX_LIFETIME) * 20);
	}

	// speed after a tick on one axis, flipped with what it had when it hit
	public static double bounce(double old, double speed, double step, double moved, float bounciness) {
		double blocked = step - moved;
		// a followed entity can push it into a wall it moves away from
		if (Math.abs(blocked) <= HIT || blocked * speed <= 0) return speed;
		return -bounciness * Mth.lerp(Mth.clamp(moved / step, 0, 1), old, speed);
	}

	public int ticks() {
		return ticks;
	}

	public void age(int age) {
		life = ticks == 0 ? 0 : (float) age / ticks;
		if (context == null) return;
		context.values.put("age", age / 20F);
		context.values.put("life", life);
	}

	public float get(FormulaNumber number) {
		return number.get(context);
	}

	public float get(FormulaNumber from, @Nullable FormulaNumber to) {
		return to == null ? get(from) : Mth.lerp(life, get(from), get(to));
	}

	public Vec3 get(Three three) {
		return new Vec3(get(three.x()), get(three.y()), get(three.z()));
	}

	public Vec3 get(Three from, @Nullable Three to) {
		return to == null ? get(from) : get(from).lerp(get(to), life);
	}
}
