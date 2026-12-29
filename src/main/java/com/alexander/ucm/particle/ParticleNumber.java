package com.alexander.ucm.particle;

import com.alexander.ucm.anim.molang.Molang;
import com.alexander.ucm.anim.molang.MolangContext;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;

public record ParticleNumber(float number, @Nullable Molang formula, float min, float max) {
	float get(@Nullable MolangContext context) {
		return formula == null ? number : Mth.clamp(formula.eval(context), min, max);
	}

	public record Three(ParticleNumber x, ParticleNumber y, ParticleNumber z) {
	}
}
