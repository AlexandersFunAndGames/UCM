package com.alexander.ucm.anim;

import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

// while the blade is live it plays the effect where it touches a block
public record AnimationContact(float from, float to, ResourceLocation effect, InteractionHand hand, float every, Map<String, Float> values) {
	static final Set<String> KEYS = Set.of("from", "to", "effect", "hand", "every", "values");
	public static final int MAX_ROWS = 8;

	public static Map<ResourceLocation, List<AnimationContact>> load(Map<ResourceLocation, JsonElement> files, Map<Where, Animation> spots) {
		return AnimationRows.load(files, spots, "contacts",
			(animation, json, at, parser, errors) -> parse(animation, json, at, parser, errors, (row, where) -> {}));
	}

	public static List<AnimationContact> parse(Animation animation, JsonElement json, Where at, Parser parser, List<LoadError> errors,
		BiConsumer<AnimationContact, Where> check) {
		return AnimationRows.rows(json, at, KEYS, "{\"from\": 0.2, \"to\": 0.45, \"effect\": \"mypack:sparks\"}", parser, errors, (object, index, where) -> {
			if (index >= MAX_ROWS) parser.fail(where, "an animation can have " + MAX_ROWS + " contact rows at most");
			float from = AnimationRows.time(object, "from", animation, where, parser);
			float to = AnimationRows.time(object, "to", animation, where, parser);
			if (to < from) parser.fail(where.child("to"), "can't be before \"from\"");
			ResourceLocation effect = AnimationEffect.effect(object, animation, where, parser);
			AnimationContact row = new AnimationContact(from, to, effect, hand(object, where, parser), every(object, where, parser),
				AnimationEffect.values(object, where, parser));
			if (effect != null) check.accept(row, where);
			return row;
		});
	}

	private static InteractionHand hand(JsonObject object, Where where, Parser parser) {
		if (!object.has("hand")) return InteractionHand.MAIN_HAND;
		String hand = object.get("hand") instanceof JsonPrimitive p ? p.getAsString() : "";
		if (hand.equals("off")) return InteractionHand.OFF_HAND;
		if (!hand.equals("main")) parser.fail(where.child("hand"), "use \"main\" or \"off\"");
		return InteractionHand.MAIN_HAND;
	}

	private static float every(JsonObject object, Where where, Parser parser) {
		if (!object.has("every")) return 0;
		if (object.get("every") instanceof JsonPrimitive p && p.isNumber()) {
			float every = p.getAsFloat();
			if (every == 0 || every >= 0.03F && every <= 2) return every;
		}
		parser.fail(where.child("every"), "expected 0, or seconds from 0.03 to 2");
		return 0;
	}
}
