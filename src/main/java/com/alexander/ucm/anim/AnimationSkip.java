package com.alexander.ucm.anim;

import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;
import java.util.Set;

public record AnimationSkip(int index, float from, float to) {
	static final Set<String> KEYS = Set.of("from", "to", "when");

	public static Map<ResourceLocation, List<AnimationSkip>> load(Map<ResourceLocation, JsonElement> files, Map<Where, Animation> spots) {
		return AnimationRows.load(files, spots, "skips", AnimationSkip::parse);
	}

	public static List<AnimationSkip> parse(Animation animation, JsonElement json, Where at, Parser parser, List<LoadError> errors) {
		return AnimationRows.rows(json, at, KEYS, "{\"from\": 0.3, \"to\": 2, \"when\": \"land\"}", parser, errors, (object, index, where) -> {
			float from = AnimationRows.time(object, "from", animation, where, parser), to = AnimationRows.time(object, "to", animation, where, parser);
			if (from >= to) parser.fail(where.child("to"), "has to be above \"from\"");
			if (!new JsonPrimitive("land").equals(object.get("when")))
				parser.fail(where.child("when"), object.has("when") ? "expected \"land\"" : "missing \"when\"");
			return new AnimationSkip(index, from, to);
		});
	}

	public static boolean landing(List<AnimationSkip> rows, Playing playing, long from, long to) {
		List<Pass> passes = Pass.between(playing.animation(), Animator.seconds(playing, from), Animator.seconds(playing, to));
		return rows.stream().anyMatch(row -> passes.stream().anyMatch(row::holds));
	}

	public boolean holds(Pass pass) {
		return pass.to() >= from && pass.from() < to;
	}

	public double before(Animation animation, Pass pass) {
		return pass.index() * (double) animation.length() + from - Animator.JUST_BEFORE;
	}

	public double target(Animation animation, Pass pass) {
		return pass.index() * (double) animation.length() + to;
	}
}
