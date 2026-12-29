package com.alexander.ucm.particle;

import com.alexander.ucm.anim.AnimationValues;
import com.alexander.ucm.anim.molang.Molang;
import com.alexander.ucm.particle.ParticleNumber.Three;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.CompileException;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import static com.alexander.ucm.script.CustomParticle.MAX_COUNT;
import static com.alexander.ucm.script.CustomParticle.MAX_GRAVITY;
import static com.alexander.ucm.script.CustomParticle.MAX_LIFETIME;
import static com.alexander.ucm.script.CustomParticle.MAX_PATH;
import static com.alexander.ucm.script.CustomParticle.MAX_SIZE;
import static com.alexander.ucm.script.CustomParticle.MAX_SPEED;
import static com.alexander.ucm.script.CustomParticle.MAX_SPIN;

final class ParticleParser {
	private static final Set<String> KEYS = Set.of("texture", "motion", "speed_spread", "gravity", "drag", "acceleration", "path", "lifetime", "lifetime_spread",
		"size", "size_end", "color", "color_end", "opacity", "opacity_end", "spin", "frame_time", "glow", "collide", "bounciness", "face", "trail", "on_end", "values");
	private static final float SHORTEST_FRAME = 0.001F, TICK = 0.05F;

	private final ResourceLocation file;
	private final Parser parser;
	private boolean formulas;
	private AnimationValues values = AnimationValues.NONE;

	private ParticleParser(ResourceLocation file, Parser parser) {
		this.file = file;
		this.parser = parser;
	}

	@Nullable
	static ParticleFile parse(ResourceLocation file, JsonElement json, Parser parser) {
		if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");
		ParticleFile particle = new ParticleParser(file, parser).read(object);
		return parser.failed() ? null : particle;
	}

	private ParticleFile read(JsonObject json) {
		checkKeys(json, "", KEYS);
		// formulas are checked against these
		if (json.has("values")) values = values(json.get("values"));
		ResourceLocation texture = json.has("texture") ? id(json.get("texture"), "texture", ResourceLocation.DEFAULT_NAMESPACE)
			: parser.fail("texture", "missing \"texture\"");
		Three motion = three(json, "motion", 0F, -MAX_SPEED, MAX_SPEED);
		ParticleNumber speedSpread = number(json, "speed_spread", 0F, 0, MAX_SPEED);
		ParticleNumber gravity = number(json, "gravity", 0F, -MAX_GRAVITY, MAX_GRAVITY), drag = number(json, "drag", 0F, 0, 1);
		Three acceleration = three(json, "acceleration", null, -MAX_GRAVITY, MAX_GRAVITY), path = three(json, "path", null, -MAX_PATH, MAX_PATH);
		ParticleNumber lifetime = number(json, "lifetime", 1F, 0, MAX_LIFETIME), lifetimeSpread = number(json, "lifetime_spread", 0F, 0, MAX_LIFETIME);
		ParticleNumber size = number(json, "size", 0.2F, 0, MAX_SIZE), sizeEnd = number(json, "size_end", null, 0, MAX_SIZE);
		Three color = three(json, "color", 1F, 0, 1), colorEnd = three(json, "color_end", null, 0, 1);
		ParticleNumber opacity = number(json, "opacity", 1F, 0, 1), opacityEnd = number(json, "opacity_end", null, 0, 1);
		ParticleNumber spin = number(json, "spin", 0F, -MAX_SPIN, MAX_SPIN), frameTime = number(json, "frame_time", 0.1F, SHORTEST_FRAME, MAX_LIFETIME);
		boolean glow = json.has("glow") && flag(json.get("glow"), "glow");
		ParticleFile.Collide collide = word(json, "collide", ParticleFile.Collide.values());
		ParticleNumber bounciness = number(json, "bounciness", 0.5F, 0, 1);
		ParticleFile.Face face = word(json, "face", ParticleFile.Face.values());
		return new ParticleFile(file, json, texture, motion, speedSpread, gravity, drag, acceleration, path, lifetime, lifetimeSpread, size, sizeEnd,
			color, colorEnd, opacity, opacityEnd, spin, frameTime, glow, collide, bounciness, face, trail(json.get("trail")), end(json.get("on_end")),
			values, formulas);
	}

	private void checkKeys(JsonObject json, String at, Set<String> known) {
		for (String key : json.keySet()) {
			if (!known.contains(key)) parser.fail(at + key, "unknown key '" + key + "'");
		}
	}

	@Nullable
	private ResourceLocation id(@Nullable JsonElement json, String at, String namespace) {
		ResourceLocation id = json instanceof JsonPrimitive p && p.isString() ? Parser.id(p.getAsString(), namespace) : null;
		return id == null || id.getPath().isEmpty() ? parser.fail(at, "expected a name like \"" + namespace + ":flame\"") : id;
	}

	private boolean flag(JsonElement json, String at) {
		if (json instanceof JsonPrimitive p && p.isBoolean()) return p.getAsBoolean();
		parser.fail(at, "expected true or false");
		return false;
	}

	@Nullable
	private <E extends Enum<E>> E word(JsonObject json, String key, E[] words) {
		if (!json.has(key)) return words[0];
		String given = json.get(key) instanceof JsonPrimitive p ? p.getAsString() : "";
		for (E word : words) {
			if (given.equals(word.name().toLowerCase(Locale.ROOT))) return word;
		}
		return parser.fail(key, "use one of " + Arrays.stream(words).map(word -> word.name().toLowerCase(Locale.ROOT)).collect(Collectors.joining(", ")));
	}

	@Nullable
	private ParticleNumber number(JsonObject json, String key, @Nullable Float fallback, float min, float max) {
		if (json.has(key)) return number(json.get(key), key, min, max);
		return fallback == null ? null : new ParticleNumber(fallback, null, min, max);
	}

	@Nullable
	private ParticleNumber number(JsonElement json, String at, float min, float max) {
		if (!(json instanceof JsonPrimitive p) || p.isBoolean()) return parser.fail(at, "expected a number or a formula");
		if (p.isNumber()) {
			float value = p.getAsFloat();
			if (!(value >= min && value <= max)) return parser.fail(at, "has to be from " + plain(min) + " to " + plain(max) + ", not " + p);
			return new ParticleNumber(value, null, min, max);
		}
		try {
			Molang formula = Molang.compile(p.getAsString(), new Where(file, at));
			if (!formula.queries().isEmpty()) {
				return parser.fail(at, "can't read q." + formula.queries().iterator().next() + ", a particle has no entity. Pass it in as a value instead");
			}
			for (String name : formula.reads()) {
				if (!ParticleLife.BUILT_IN.contains(name) && !values.defaults().containsKey(name) && !values.broken().contains(name)) {
					return parser.fail(at, "there is no v." + name + " here, add it under values or use v.age, v.life or v.random_1 to v.random_4");
				}
			}
			formulas = true;
			return new ParticleNumber(0, formula, min, max);
		} catch (CompileException e) {
			return parser.fail(at, e.getMessage());
		}
	}

	private static String plain(float limit) {
		return limit == (int) limit ? String.valueOf((int) limit) : String.valueOf(limit);
	}

	@Nullable
	private Three three(JsonObject json, String key, @Nullable Float fallback, float min, float max) {
		if (!json.has(key)) {
			if (fallback == null) return null;
			ParticleNumber same = new ParticleNumber(fallback, null, min, max);
			return new Three(same, same, same);
		}
		if (!(json.get(key) instanceof JsonArray list) || list.size() != 3) return parser.fail(key, "expected a list of three numbers or formulas");
		return new Three(number(list.get(0), key + "[0]", min, max), number(list.get(1), key + "[1]", min, max), number(list.get(2), key + "[2]", min, max));
	}

	@Nullable
	private ParticleFile.Trail trail(@Nullable JsonElement json) {
		if (json == null) return null;
		if (!(json instanceof JsonObject trail)) return parser.fail("trail", "expected an object like {\"particle\": \"smoke\", \"every\": 0.1}");
		checkKeys(trail, "trail.", Set.of("particle", "every"));
		ParticleNumber every = trail.has("every") ? number(trail.get("every"), "trail.every", TICK, MAX_LIFETIME) : new ParticleNumber(0.1F, null, TICK, MAX_LIFETIME);
		return new ParticleFile.Trail(id(trail.get("particle"), "trail.particle", file.getNamespace()), every);
	}

	@Nullable
	private ParticleFile.End end(@Nullable JsonElement json) {
		if (json == null) return null;
		if (!(json instanceof JsonObject end)) return parser.fail("on_end", "expected an object like {\"particle\": \"smoke\", \"count\": 5}");
		checkKeys(end, "on_end.", Set.of("particle", "count"));
		ParticleNumber count = end.has("count") ? number(end.get("count"), "on_end.count", 0, MAX_COUNT) : new ParticleNumber(1, null, 0, MAX_COUNT);
		return new ParticleFile.End(id(end.get("particle"), "on_end.particle", file.getNamespace()), count);
	}

	private AnimationValues values(JsonElement json) {
		AnimationValues values = AnimationValues.parse(json, new Where(file, "values"), ParticleLife.BUILT_IN, parser);
		values.defaults().forEach((name, value) -> {
			if (value instanceof String) parser.fail("values." + name, "expected a number or true/false, formulas can't read text");
		});
		return values;
	}
}
