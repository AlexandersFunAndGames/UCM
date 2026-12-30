package com.alexander.ucm.anim;

import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

// true and false are 1 and 0
public record AnimationEffect(float time, ResourceLocation effect, Map<String, Float> values) {
	static final Set<String> KEYS = Set.of("time", "effect", "values");

	public static Map<ResourceLocation, List<AnimationEffect>> load(Map<ResourceLocation, JsonElement> files, Map<Where, Animation> spots) {
		return AnimationRows.load(files, spots, "effects",
			(animation, json, at, parser, errors) -> parse(animation, PlayRows.ready(json), at, parser, errors, (row, where) -> {}));
	}

	static List<AnimationEffect> parse(Animation animation, JsonElement json, Where at, Parser parser, List<LoadError> errors,
		BiConsumer<AnimationEffect, Where> check) {
		return AnimationRows.rows(json, at, KEYS, "{\"time\": 0.5, \"effect\": \"mypack:slash\"}", parser, errors, (object, index, where) -> {
			float time = AnimationRows.time(object, "time", animation, where, parser);
			ResourceLocation effect = effect(object, animation, where, parser);
			AnimationEffect row = new AnimationEffect(time, effect, values(object, where, parser));
			if (effect != null) check.accept(row, where);
			return row;
		});
	}

	@Nullable
	static ResourceLocation effect(JsonObject object, Animation animation, Where where, Parser parser) {
		ResourceLocation effect = object.get("effect") instanceof JsonPrimitive p && p.isString()
			? Parser.id(p.getAsString(), animation.id().getNamespace()) : null;
		if (effect != null && !effect.getPath().isEmpty()) return effect;
		parser.fail(where.child("effect"), "expected an effect id like \"mypack:slash\"");
		return null;
	}

	static Map<String, Float> values(JsonObject object, Where where, Parser parser) {
		if (!object.has("values")) return Map.of();
		Map<String, Float> values = new HashMap<>();
		if (!(object.get("values") instanceof JsonObject given)) {
			parser.fail(where.child("values"), "expected an object like {\"power\": 2}");
			return values;
		}
		given.entrySet().forEach(value -> {
			if (!(value.getValue() instanceof JsonPrimitive p) || p.isString()) {
				parser.fail(where.child("values").child(value.getKey()), "expected a number, true or false");
			} else {
				float number = p.isBoolean() ? p.getAsBoolean() ? 1 : 0 : p.getAsFloat();
				if (Float.isFinite(number)) values.put(value.getKey(), number);
				else parser.fail(where.child("values").child(value.getKey()), "expected a number, true or false");
			}
		});
		return values;
	}
}
