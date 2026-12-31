package com.alexander.ucm.anim;

import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record AnimationSkip(int index, float from, float to, When when) {
	static final Set<String> KEYS = Set.of("from", "to", "when");

	// BLOCK is the pack's own condition, only the server knows what's in it
	public enum When {
		LAND, HIT, WALL, RELEASE, BLOCK
	}

	public static Map<ResourceLocation, List<AnimationSkip>> load(Map<ResourceLocation, JsonElement> files, Map<Where, Animation> spots) {
		return AnimationRows.load(files, spots, "skips", AnimationSkip::parse);
	}

	public static List<AnimationSkip> parse(Animation animation, JsonElement json, Where at, Parser parser, List<LoadError> errors) {
		return AnimationRows.rows(json, at, KEYS, "{\"from\": 0.3, \"to\": 2, \"when\": \"land\"}", parser, errors, (object, index, where) -> {
			float from = AnimationRows.time(object, "from", animation, where, parser), to = AnimationRows.time(object, "to", animation, where, parser);
			if (from >= to) parser.fail(where.child("to"), "has to be above \"from\"");
			return new AnimationSkip(index, from, to, when(object.get("when"), where.child("when"), parser));
		});
	}

	@Nullable
	private static When when(@Nullable JsonElement json, Where at, Parser parser) {
		if (json == null) return parser.fail(at, "missing \"when\"");
		if (isBlock(json)) return When.BLOCK;
		return switch (json instanceof JsonPrimitive p ? p.getAsString() : "") {
			case "land" -> When.LAND;
			case "hit" -> When.HIT;
			case "wall" -> When.WALL;
			case "release" -> When.RELEASE;
			default -> parser.fail(at, "expected \"land\", \"hit\", \"wall\", \"release\" or a block that gives true or false");
		};
	}

	public static boolean isBlock(@Nullable JsonElement when) {
		return when instanceof JsonObject || when instanceof JsonPrimitive p && (p.isBoolean() || p.isString() && p.getAsString().startsWith("$"));
	}

	static JsonObject forClients(JsonObject row) {
		if (isBlock(row.get("when"))) row.add("when", new JsonObject());
		return row;
	}

	public static boolean landing(List<AnimationSkip> rows, Playing playing, long from, long to) {
		List<Pass> passes = Pass.between(playing.animation(), Animator.seconds(playing, from), Animator.seconds(playing, to));
		return rows.stream().anyMatch(row -> row.when == When.LAND && passes.stream().anyMatch(row::holds));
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
