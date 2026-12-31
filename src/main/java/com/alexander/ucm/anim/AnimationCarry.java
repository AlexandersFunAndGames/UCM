package com.alexander.ucm.anim;

import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;
import java.util.Set;

public record AnimationCarry(float from, float to) {
	static final Set<String> KEYS = Set.of("from", "to");

	public static Map<ResourceLocation, List<AnimationCarry>> load(Map<ResourceLocation, JsonElement> files, Map<Where, Animation> spots) {
		return AnimationRows.load(files, spots, "carry", AnimationCarry::parse);
	}

	public static List<AnimationCarry> parse(Animation animation, JsonElement json, Where at, Parser parser, List<LoadError> errors) {
		return AnimationRows.rows(json, at, KEYS, "{\"from\": 0.3, \"to\": 0.6}", parser, errors, (object, index, where) -> {
			float from = AnimationRows.time(object, "from", animation, where, parser), to = AnimationRows.time(object, "to", animation, where, parser);
			if (from >= to) parser.fail(where.child("to"), "has to be above \"from\"");
			return new AnimationCarry(from, to);
		});
	}

	// the tick reaching to counts, a jump landing on to doesn't
	boolean holds(Pass pass) {
		return pass.to() >= from && pass.from() < to - 1e-5;
	}
}
