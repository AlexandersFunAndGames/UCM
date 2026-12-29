package com.alexander.ucm.effect;

import com.alexander.ucm.anim.AnimationValues;
import com.alexander.ucm.anim.molang.FormulaNumber;
import com.alexander.ucm.anim.molang.FormulaNumber.Three;
import com.alexander.ucm.move.MoveParser;
import com.alexander.ucm.particle.ParticleFile;
import com.alexander.ucm.script.CustomParticle;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Parser;
import com.alexander.ucm.script.node.Text;
import com.alexander.ucm.store.Behavior;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class EffectParser {
	private static final int MAX_LAYERS = 16, MAX_WEIGHT = 1000;
	private static final float LONGEST = 600, LONGEST_FADE = 60, LONGEST_KICK = 5, SHORTEST_EVERY = 0.05F;
	private static final Set<String> SOUND_KEYS = keys("sound", "volume", "pitch", "pitch_spread", "source", "follow", "loop", "fade_in", "fade_out");
	private static final Set<String> PARTICLE_KEYS = keys("particle", "count", "offset", "spread", "motion", "follow", "every", "until", "values");
	private static final Set<String> HITSTOP_KEYS = keys("length", "jitter", "who");
	private static final Set<String> FLASH_KEYS = keys("color", "strength", "length", "who");
	private static final Set<String> CAMERA_KEYS = keys("shake", "punch", "fov", "length", "who");

	private static Set<String> keys(String... own) {
		Set<String> keys = new HashSet<>(List.of(own));
		keys.addAll(List.of("type", "time", "material", "except_material", "weapon", "except_weapon"));
		return keys;
	}

	private final ResourceLocation file;
	private final Map<ResourceLocation, ParticleFile> particles;
	private final Set<ResourceLocation> particleFiles;
	// null on clients, their tags can come after the files
	@Nullable
	private final Materials.Known materials;
	private final Parser parser;
	private AnimationValues values = AnimationValues.NONE;

	private EffectParser(ResourceLocation file, Map<ResourceLocation, ParticleFile> particles, Set<ResourceLocation> particleFiles,
		@Nullable Materials.Known materials, Parser parser) {
		this.file = file;
		this.particles = particles;
		this.particleFiles = particleFiles;
		this.materials = materials;
		this.parser = parser;
	}

	@Nullable
	static EffectFile parse(ResourceLocation file, JsonElement json, Map<ResourceLocation, ParticleFile> particles, Set<ResourceLocation> particleFiles,
		@Nullable Materials.Known materials, Parser parser) {
		if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");
		EffectFile effect = new EffectParser(file, particles, particleFiles, materials, parser).read(object);
		return parser.failed() ? null : effect;
	}

	private EffectFile read(JsonObject json) {
		checkKeys(json, "", Set.of("values", "layers"));
		// formulas are checked against these
		if (json.has("values")) values = values(json.get("values"));
		List<EffectFile.Layer> layers = new ArrayList<>();
		if (!(json.get("layers") instanceof JsonArray list) || list.isEmpty() || list.size() > MAX_LAYERS) {
			parser.fail("layers", "expected a list of 1 to " + MAX_LAYERS + " layers");
		} else {
			for (int i = 0; i < list.size(); i++) layers.add(layer(list.get(i), "layers[" + i + "]"));
		}
		return new EffectFile(file, json, layers, values);
	}

	private AnimationValues values(JsonElement json) {
		AnimationValues values = AnimationValues.parse(json, new Where(file, "values"), EffectLife.BUILT_IN, parser);
		values.defaults().forEach((name, value) -> {
			if (value instanceof String) parser.fail("values." + name, "expected a number or true/false, formulas can't read text");
		});
		return values;
	}

	@Nullable
	private EffectFile.Layer layer(JsonElement json, String at) {
		if (!(json instanceof JsonObject layer)) return parser.fail(at, "expected an object like {\"type\": \"sound\", \"sound\": \"ui.button.click\"}");
		String type = layer.get("type") instanceof JsonPrimitive p ? p.getAsString() : "";
		if (type.equals("sound")) return sound(layer, at + ".");
		if (type.equals("particle")) return particles(layer, at + ".");
		if (type.equals("hitstop")) return hitstop(layer, at + ".");
		if (type.equals("flash")) return flash(layer, at + ".");
		if (type.equals("camera")) return camera(layer, at + ".");
		return parser.fail(at + ".type", "use one of sound, particle, hitstop, flash, camera");
	}

	private EffectFile.Sound sound(JsonObject json, String at) {
		checkKeys(json, at, SOUND_KEYS);
		return new EffectFile.Sound(seconds(json, at, "time", LONGEST), filter(json, at), choices(json.get("sound"), at + "sound"),
			number(json, at, "volume", 1, 0, 10), number(json, at, "pitch", 1, 0.5F, 2), seconds(json, at, "pitch_spread", 1), source(json, at),
			flag(json, at, "follow"), flag(json, at, "loop"), seconds(json, at, "fade_in", LONGEST_FADE), seconds(json, at, "fade_out", LONGEST_FADE));
	}

	private List<EffectFile.Choice> choices(@Nullable JsonElement json, String at) {
		List<EffectFile.Choice> choices = new ArrayList<>();
		if (!(json instanceof JsonArray list)) {
			choices.add(new EffectFile.Choice(sound(json, at), 1));
			return choices;
		}
		if (list.isEmpty()) parser.fail(at, "expected at least one sound");
		for (int i = 0; i < list.size(); i++) {
			String spot = at + "[" + i + "]";
			if (!(list.get(i) instanceof JsonObject choice)) {
				choices.add(new EffectFile.Choice(sound(list.get(i), spot), 1));
				continue;
			}
			checkKeys(choice, spot + ".", Set.of("sound", "weight"));
			int weight = 1;
			if (choice.has("weight")) {
				if (choice.get("weight") instanceof JsonPrimitive p && Parser.whole(p) && p.getAsInt() >= 1 && p.getAsInt() <= MAX_WEIGHT) {
					weight = p.getAsInt();
				} else parser.fail(spot + ".weight", "expected a whole number from 1 to " + MAX_WEIGHT);
			}
			choices.add(new EffectFile.Choice(sound(choice.get("sound"), spot + ".sound"), weight));
		}
		return choices;
	}

	@Nullable
	private ResourceLocation sound(@Nullable JsonElement json, String at) {
		ResourceLocation id = json instanceof JsonPrimitive p && p.isString() ? ResourceLocation.tryParse(p.getAsString()) : null;
		return id == null || id.getPath().isEmpty() ? parser.fail(at, "expected a sound like \"minecraft:entity.pig.ambient\"") : id;
	}

	@Nullable
	private SoundSource source(JsonObject json, String at) {
		if (!json.has("source")) return null;
		SoundSource source = json.get("source") instanceof JsonPrimitive p ? (SoundSource) Behavior.SOUND_SOURCE.named(p.getAsString()) : null;
		return source != null ? source : parser.fail(at + "source", "use one of " + String.join(", ", Behavior.SOUND_SOURCE.names()));
	}

	private EffectFile.Particles particles(JsonObject json, String at) {
		checkKeys(json, at, PARTICLE_KEYS);
		String name = json.get("particle") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
		ResourceLocation id = name.isEmpty() ? null : Parser.id(name, file.getNamespace());
		boolean custom = id != null && particles.containsKey(id);
		if (name.isEmpty() || id == null) {
			parser.fail(at + "particle", "expected a name like \"minecraft:flame\"");
		} else if (!custom) {
			// a plain name means vanilla here when no particle file has it
			ResourceLocation type = ResourceLocation.tryParse(name);
			if (BuiltInRegistries.PARTICLE_TYPE.getOptional(type).orElse(null) instanceof SimpleParticleType) id = type;
			else if (BuiltInRegistries.PARTICLE_TYPE.containsKey(type)) parser.fail(at + "particle", name + " needs extra settings, use a custom particle");
			else parser.fail(at + "particle", ParticleFile.unknown(id, particleFiles));
		}
		float every = seconds(json, at, "every", LONGEST);
		if (every > 0 && every < SHORTEST_EVERY) parser.fail(at + "every", "has to be 0 or at least " + SHORTEST_EVERY);
		return new EffectFile.Particles(seconds(json, at, "time", LONGEST), filter(json, at), id, custom, number(json, at, "count", 1, 0, CustomParticle.MAX_COUNT),
			three(json, at, "offset", CustomParticle.MAX_PATH), three(json, at, "spread", CustomParticle.MAX_PATH),
			three(json, at, "motion", CustomParticle.MAX_SPEED), flag(json, at, "follow"), every, seconds(json, at, "until", LONGEST),
			passed(json.get("values"), at + "values", custom ? particles.get(id) : null));
	}

	private EffectFile.Hitstop hitstop(JsonObject json, String at) {
		checkKeys(json, at, HITSTOP_KEYS);
		return new EffectFile.Hitstop(seconds(json, at, "time", LONGEST), filter(json, at), number(json, at, "length", 0.06F, 0, 1),
			seconds(json, at, "jitter", 0.5F), who(json, at));
	}

	private EffectFile.Flash flash(JsonObject json, String at) {
		checkKeys(json, at, FLASH_KEYS);
		return new EffectFile.Flash(seconds(json, at, "time", LONGEST), filter(json, at), color(json, at), number(json, at, "strength", 1, 0, 1),
			json.has("length") ? seconds(json, at, "length", LONGEST_KICK) : 0.15F, who(json, at));
	}

	private EffectFile.Camera camera(JsonObject json, String at) {
		checkKeys(json, at, CAMERA_KEYS);
		return new EffectFile.Camera(seconds(json, at, "time", LONGEST), filter(json, at),
			number(json, at, "shake", 0, 0, MoveParser.MAX_SHAKE), number(json, at, "punch", 0, -30, 30), number(json, at, "fov", 0, -0.5F, 0.5F),
			json.has("length") ? seconds(json, at, "length", LONGEST_KICK) : 0.25F, who(json, at));
	}

	private EffectFile.Who who(JsonObject json, String at) {
		if (!json.has("who")) return EffectFile.Who.SELF;
		for (EffectFile.Who who : EffectFile.Who.values()) {
			if (json.get("who") instanceof JsonPrimitive p && p.getAsString().equals(who.name().toLowerCase(Locale.ROOT))) return who;
		}
		parser.fail(at + "who", "use \"self\", \"source\" or \"both\"");
		return EffectFile.Who.SELF;
	}

	private int color(JsonObject json, String at) {
		if (!json.has("color")) return 0xFFFFFF;
		if (json.get("color") instanceof JsonPrimitive p && p.getAsString().matches("#[0-9a-fA-F]{6}"))
			return Integer.parseInt(p.getAsString().substring(1), 16);
		parser.fail(at + "color", "expected a color like \"#ff8000\"");
		return 0xFFFFFF;
	}

	private EffectFile.Filter filter(JsonObject json, String at) {
		return new EffectFile.Filter(materials(json, at, "material", false), materials(json, at, "except_material", false),
			materials(json, at, "weapon", true), materials(json, at, "except_weapon", true));
	}

	private Set<ResourceLocation> materials(JsonObject json, String at, String key, boolean weapon) {
		if (!json.has(key)) return Set.of();
		JsonElement value = json.get(key);
		Iterable<JsonElement> list = value instanceof JsonArray array ? array : List.of(value);
		Set<ResourceLocation> ids = new LinkedHashSet<>();
		for (JsonElement entry : list) {
			ResourceLocation id = entry instanceof JsonPrimitive p && p.isString() ? Parser.id(p.getAsString(), file.getNamespace()) : null;
			if (id == null || id.getPath().isEmpty()) parser.fail(at + key, "expected a material like \"ucm:metal\" or a list of them");
			else if (materials != null && !(weapon ? materials.items() : materials.entities()).contains(id)) parser.fail(at + key, missing(id, weapon));
			else ids.add(id);
		}
		if (value instanceof JsonArray array && array.isEmpty()) parser.fail(at + key, "expected at least one material");
		return ids;
	}

	private String missing(ResourceLocation id, boolean weapon) {
		if (weapon && materials.entities().contains(id)) return "'" + id + "' is an entity material, it can't be a weapon";
		if (!weapon && materials.items().contains(id)) return "'" + id + "' is an item material, it can't be what was hit";
		return "no " + (weapon ? "item" : "entity type") + " tag backs the material '" + id + "'";
	}

	// the values a custom particle gets, it has to declare them
	private Map<String, FormulaNumber> passed(@Nullable JsonElement json, String at, @Nullable ParticleFile particle) {
		Map<String, FormulaNumber> passed = new LinkedHashMap<>();
		if (json == null) return passed;
		if (!(json instanceof JsonObject object)) {
			parser.fail(at, "expected an object like {\"heat\": 1}");
			return passed;
		}
		object.entrySet().forEach(entry -> {
			String spot = at + "." + entry.getKey();
			if (particle == null || !particle.values().defaults().containsKey(entry.getKey())) {
				parser.fail(spot, "the particle has no value '" + entry.getKey() + "'");
			} else if (entry.getValue() instanceof JsonPrimitive p && p.isBoolean()) {
				passed.put(entry.getKey(), new FormulaNumber(p.getAsBoolean() ? 1 : 0, null, 0, 1));
			} else passed.put(entry.getKey(), number(entry.getValue(), spot, -Float.MAX_VALUE, Float.MAX_VALUE));
		});
		return passed;
	}

	private void checkKeys(JsonObject json, String at, Set<String> known) {
		for (String key : json.keySet()) {
			if (!known.contains(key)) parser.fail(at + key, "unknown key '" + key + "'");
		}
	}

	private boolean flag(JsonObject json, String at, String key) {
		if (!json.has(key)) return false;
		if (json.get(key) instanceof JsonPrimitive p && p.isBoolean()) return p.getAsBoolean();
		parser.fail(at + key, "expected true or false");
		return false;
	}

	private float seconds(JsonObject json, String at, String key, float max) {
		if (!json.has(key)) return 0;
		if (json.get(key) instanceof JsonPrimitive p && p.isNumber() && p.getAsFloat() >= 0 && p.getAsFloat() <= max) return p.getAsFloat();
		parser.fail(at + key, "expected a number from 0 to " + Text.format((double) max));
		return 0;
	}

	@Nullable
	private FormulaNumber number(JsonElement json, String at, float min, float max) {
		return FormulaNumber.parse(json, at, min, max, values, EffectLife.BUILT_IN, "v.age or v.random_1 to v.random_4",
			"effects only read values. Pass it in as a value instead", file, parser);
	}

	@Nullable
	private FormulaNumber number(JsonObject json, String at, String key, float fallback, float min, float max) {
		return json.has(key) ? number(json.get(key), at + key, min, max) : new FormulaNumber(fallback, null, min, max);
	}

	@Nullable
	private Three three(JsonObject json, String at, String key, float max) {
		if (!json.has(key)) {
			FormulaNumber zero = new FormulaNumber(0, null, -max, max);
			return new Three(zero, zero, zero);
		}
		if (!(json.get(key) instanceof JsonArray list) || list.size() != 3) return parser.fail(at + key, "expected a list of three numbers or formulas");
		return new Three(number(list.get(0), at + key + "[0]", -max, max), number(list.get(1), at + key + "[1]", -max, max),
			number(list.get(2), at + key + "[2]", -max, max));
	}
}
