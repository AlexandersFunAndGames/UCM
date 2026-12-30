package com.alexander.ucm.anim.molang;

import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.CompileException;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;
import java.util.function.Function;

// a number or a formula over values, for particles and effects
public record FormulaNumber(float number, @Nullable Molang formula, float min, float max) {
	public float get(@Nullable MolangContext context) {
		return formula == null ? number : Mth.clamp(formula.eval(context), min, max);
	}

	public record Three(FormulaNumber x, FormulaNumber y, FormulaNumber z) {
	}

	@Nullable
	public static FormulaNumber parse(JsonElement json, String at, float min, float max, Function<Molang, String> refusal,
		ResourceLocation file, Parser parser) {
		if (!(json instanceof JsonPrimitive p) || p.isBoolean()) return parser.fail(at, "expected a number or a formula");
		if (p.isNumber()) {
			float value = p.getAsFloat();
			if (!(value >= min && value <= max)) return parser.fail(at, "has to be from " + plain(min) + " to " + plain(max) + ", not " + p);
			return new FormulaNumber(value, null, min, max);
		}
		try {
			Molang formula = Molang.compile(p.getAsString(), new Where(file, at));
			String why = refusal.apply(formula);
			return why == null ? new FormulaNumber(0, formula, min, max) : parser.fail(at, why);
		} catch (CompileException e) {
			return parser.fail(at, e.getMessage());
		}
	}

	private static String plain(float limit) {
		return limit == (int) limit ? String.valueOf((int) limit) : String.valueOf(limit);
	}
}
