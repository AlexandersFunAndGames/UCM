package com.alexander.ucm.effect;

import com.alexander.ucm.anim.AnimationValues;
import com.alexander.ucm.anim.molang.FormulaNumber;
import com.alexander.ucm.anim.molang.FormulaNumber.Three;
import com.alexander.ucm.move.Fields;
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
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;

final class EffectParser {
	private static final int MAX_LAYERS = 16, MAX_WEIGHT = 1000, MAX_TEXT = 200;
	private static final float LONGEST = 600, LONGEST_FADE = 60, LONGEST_KICK = 5, LONGEST_SCREEN_FADE = 5, SHORTEST_EVERY = 0.05F, FARTHEST_PIXELS = 1024,
		FASTEST_SCROLL = 10, FASTEST_WAVE = 10;
	private static final Set<String> SHARED_KEYS = keys();
	private static final Set<String> SOUND_KEYS = keys("sound", "volume", "pitch", "pitch_spread", "source", "follow", "loop", "fade_in", "fade_out");
	private static final Set<String> PARTICLE_KEYS = keys("particle", "count", "offset", "spread", "motion", "follow", "every", "until", "values", "anchor",
		"hand");
	private static final Set<String> PHOTON_KEYS = keys("fx", "anchor", "hand", "offset", "rotation", "scale", "speed", "follow", "turn", "length");
	private static final Set<String> TRAIL_KEYS = keys("length", "from", "to", "hand", "color", "end_color", "alpha", "linger", "width", "taper",
		"texture", "blend", "glow", "edge", "ramp", "rim", "rim_color", "solid", "ragged", "grain", "out", "streak", "lies");
	private static final Set<String> HITSTOP_KEYS = keys("length", "jitter", "who");
	private static final Set<String> FLASH_KEYS = keys("color", "strength", "length", "who");
	private static final Set<String> CAMERA_KEYS = keys("shake", "punch", "fov", "length", "who");
	private static final Set<String> SCREEN_KEYS = keys("look", "color", "strength", "fade_in", "length", "fade_out", "blend", "texture", "size", "center",
		"speed", "shader", "inputs", "who");
	private static final Set<String> ENTITY_KEYS = keys("look", "color", "strength", "fade_in", "length", "fade_out", "pulse", "pulse_depth", "blend",
		"texture", "size", "scroll", "every", "linger", "hand", "glow", "shader", "inputs", "who");

	private static final Set<String> TEXT_KEYS = keys("text", "number", "decimals", "color", "size", "anchor", "hand", "offset", "rise", "spread",
		"pop", "length", "fade_out", "through_walls", "shadow", "seen_by");

	private static final Set<String> WORLD_KEYS = keys("look", "anchor", "hand", "offset", "strength", "length", "fade_out");
	static {
		WORLD_KEYS.addAll(EffectFile.World.Look.ALL_KEYS);
	}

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
		Fields.unknownKeys(json, Set.of("values", "layers"), "", parser);
		// formulas are checked against these
		if (json.has("values")) values = values(json.get("values"));
		List<EffectFile.Layer> layers = new ArrayList<>();
		if (!(json.get("layers") instanceof JsonArray list) || list.isEmpty() || list.size() > MAX_LAYERS) {
			parser.fail("layers", "expected a list of 1 to " + MAX_LAYERS + " layers");
		} else {
			for (int i = 0; i < list.size(); i++) {
				EffectFile.Layer layer = layer(list.get(i), "layers[" + i + "]");
				if (layer != null) layers.add(layer);
			}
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
		if (type.equals("trail")) return trail(layer, at + ".");
		if (type.equals("hitstop")) return hitstop(layer, at + ".");
		if (type.equals("flash")) return flash(layer, at + ".");
		if (type.equals("camera")) return camera(layer, at + ".");
		if (type.equals("screen")) return screen(layer, at + ".");
		if (type.equals("entity")) return entity(layer, at + ".");
		if (type.equals("photon")) return photon(layer, at + ".");
		if (type.equals("world")) return world(layer, at + ".");
		if (type.equals("text")) return text(layer, at + ".");
		ResourceLocation custom = type.indexOf(':') < 0 ? null : ResourceLocation.tryParse(type);
		if (custom != null) return custom(layer, at + ".", custom);
		return parser.fail(at + ".type", "use one of sound, particle, trail, hitstop, flash, camera, screen, entity, photon, world, text");
	}

	@Nullable
	private EffectFile.Custom custom(JsonObject json, String at, ResourceLocation type) {
		BiFunction<JsonObject, BiConsumer<String, String>, Object> reader = LayerTypes.reader(type);
		if (reader == null) {
			// a client can be without the mod that adds it, it plays the rest
			return materials == null ? null : parser.fail(at + "type", "unknown layer type '" + type + "', is the mod that adds it installed?");
		}
		JsonObject own = json.deepCopy();
		SHARED_KEYS.forEach(own::remove);
		Object data;
		try {
			data = reader.apply(own, (key, message) -> parser.fail(at + key, message));
		} catch (RuntimeException e) {
			// addon code, one bad file can't stop the whole load
			return parser.fail(at + "type", type + " couldn't read this layer: " + e);
		}
		return new EffectFile.Custom(seconds(json, at, "time", LONGEST), filter(json, at), type, data);
	}

	private EffectFile.Sound sound(JsonObject json, String at) {
		Fields.unknownKeys(json, SOUND_KEYS, at, parser);
		return new EffectFile.Sound(seconds(json, at, "time", LONGEST), filter(json, at), choices(json.get("sound"), at + "sound"),
			number(json, at, "volume", 1, 0, 10), number(json, at, "pitch", 1, 0.5F, 2), seconds(json, at, "pitch_spread", 1), source(json, at),
			Fields.flag(json, "follow", false, at, parser), Fields.flag(json, "loop", false, at, parser),
			seconds(json, at, "fade_in", LONGEST_FADE), seconds(json, at, "fade_out", LONGEST_FADE));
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
			Fields.unknownKeys(choice, Set.of("sound", "weight"), spot + ".", parser);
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
		Fields.unknownKeys(json, PARTICLE_KEYS, at, parser);
		String name = json.get("particle") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
		ResourceLocation id = name.isEmpty() ? null : Parser.id(name, file.getNamespace());
		boolean custom = id != null && particles.containsKey(id);
		boolean block = false;
		if (name.isEmpty() || id == null) {
			parser.fail(at + "particle", "expected a name like \"minecraft:flame\"");
		} else if (!custom) {
			// a plain name means vanilla here when no particle file has it
			ResourceLocation type = ResourceLocation.tryParse(name);
			ParticleType<?> vanilla = BuiltInRegistries.PARTICLE_TYPE.getOptional(type).orElse(null);
			if (vanilla != null) block = EffectFile.blockParticle(vanilla);
			if (block || vanilla instanceof SimpleParticleType) id = type;
			else if (vanilla != null) parser.fail(at + "particle", name + " needs extra settings, use a custom particle");
			else parser.fail(at + "particle", ParticleFile.unknown(id, particleFiles));
		}
		float every = seconds(json, at, "every", LONGEST);
		if (every > 0 && every < SHORTEST_EVERY) parser.fail(at + "every", "has to be 0 or at least " + SHORTEST_EVERY);
		return new EffectFile.Particles(seconds(json, at, "time", LONGEST), filter(json, at), id, custom, block, number(json, at, "count", 1, 0, CustomParticle.MAX_COUNT),
			anchor(json, at, "anchor", EffectFile.Anchor.Point.ENTITY), hand(json, at),
			three(json, at, "offset", CustomParticle.MAX_PATH), three(json, at, "spread", CustomParticle.MAX_PATH),
			three(json, at, "motion", CustomParticle.MAX_SPEED), Fields.flag(json, "follow", false, at, parser), every, seconds(json, at, "until", LONGEST),
			passed(json.get("values"), at + "values", custom ? particles.get(id) : null));
	}

	private EffectFile.PhotonFx photon(JsonObject json, String at) {
		Fields.unknownKeys(json, PHOTON_KEYS, at, parser);
		// only clients know which fx exist
		ResourceLocation fx = json.get("fx") instanceof JsonPrimitive p && p.isString() ? ResourceLocation.tryParse(p.getAsString()) : null;
		if (fx == null || fx.getPath().isEmpty()) parser.fail(at + "fx", "expected the id of a Photon fx like \"mypack:fire_burst\"");
		EffectFile.Turn turn = named(EffectFile.Turn.values(), json.get("turn"));
		if (json.has("turn") && turn == null) parser.fail(at + "turn", "use \"none\", \"entity\", \"look\", \"swing\" or \"blade\"");
		if (turn == EffectFile.Turn.SWING && !values.defaults().keySet().containsAll(List.of("dir_x", "dir_y", "dir_z")))
			parser.fail(at + "turn", "declare dir_x, dir_y and dir_z under values to turn with the swing");
		return new EffectFile.PhotonFx(seconds(json, at, "time", LONGEST), filter(json, at), fx,
			anchor(json, at, "anchor", EffectFile.Anchor.Point.ENTITY), hand(json, at), three(json, at, "offset", CustomParticle.MAX_PATH),
			numbers(json, at, "rotation", 360, "degrees"), number(json, at, "scale", 1, 0.01F, 100), number(json, at, "speed", 1, 0, 10),
			!json.has("follow") || Fields.flag(json, "follow", false, at, parser), turn, seconds(json, at, "length", LONGEST));
	}

	private EffectFile.Trail trail(JsonObject json, String at) {
		Fields.unknownKeys(json, TRAIL_KEYS, at, parser);
		if (json.has("rim_color") && !json.has("rim")) parser.fail(at + "rim_color", "give the trail a rim to color");
		if (json.has("grain") && !json.has("ragged")) parser.fail(at + "grain", "only a ragged trail has grain");
		int color = color(json, at, "color", 0xFFFFFF);
		float linger = ranged(json, at, "linger", 0.2F, 0.05F, 2);
		boolean streak = json.has("streak");
		if (streak && json.has("to")) parser.fail(at + "to", "a streak follows from alone, take to out");
		if (!streak && json.has("lies")) parser.fail(at + "lies", "only a streak lies flat, give it a streak width");
		String lies = json.get("lies") instanceof JsonPrimitive p ? p.getAsString() : "";
		if (json.has("lies") && !lies.equals("camera") && !lies.equals("ground")) parser.fail(at + "lies", "use \"camera\" or \"ground\"");
		EffectFile.Anchor from = anchor(json, at, "from", streak ? EffectFile.Anchor.Point.BLADE_TIP : EffectFile.Anchor.Point.BLADE_BASE);
		return new EffectFile.Trail(seconds(json, at, "time", LONGEST), filter(json, at), seconds(json, at, "length", LONGEST),
			from, streak ? from : anchor(json, at, "to", EffectFile.Anchor.Point.BLADE_TIP), hand(json, at),
			color, color(json, at, "end_color", color), number(json, at, "alpha", 0.8F, 0, 1), linger,
			ranged(json, at, "width", 1, 0.1F, 4), ranged(json, at, "taper", 0, 0, 1),
			json.has("texture") ? parser.id(json.get("texture"), at + "texture", ResourceLocation.DEFAULT_NAMESPACE) : null,
			blend(json, at, EffectFile.Blend.NORMAL), !json.has("glow") || Fields.flag(json, "glow", false, at, parser), edge(json, at), ramp(json, at),
			ranged(json, at, "rim", 0, 0, 0.5F), color(json, at, "rim_color", 0xFFFFFF), ranged(json, at, "solid", 0, 0, 1),
			ranged(json, at, "ragged", 0, 0, 1), ranged(json, at, "grain", 1, 0.25F, 8), ranged(json, at, "out", linger, 0.05F, 2),
			ranged(json, at, "streak", 0, 0.01F, 8), lies.equals("ground"));
	}

	private List<Integer> ramp(JsonObject json, String at) {
		List<Integer> ramp = new ArrayList<>();
		if (!json.has("ramp")) return ramp;
		if (!(json.get("ramp") instanceof JsonArray list) || list.size() < 2 || list.size() > 8) {
			parser.fail(at + "ramp", "expected a list of 2 to 8 colors");
			return ramp;
		}
		for (int i = 0; i < list.size(); i++) ramp.add(color(list.get(i), at + "ramp[" + i + "]", 0xFFFFFF));
		return ramp;
	}

	@Nullable
	private EffectFile.Anchor anchor(JsonObject json, String at, String key, EffectFile.Anchor fallback) {
		if (!json.has(key)) return fallback;
		if (json.get(key) instanceof JsonObject object)
			return object.has("point") ? moved(object, at + key + ".") : bone(object, at + key + ".");
		EffectFile.Anchor.Point point = point(json.get(key));
		if (point != null) return point;
		return parser.fail(at + key,
			"use \"entity\", \"hand\", \"blade_base\", \"blade_tip\", \"contact\", {\"bone\": \"right_arm\"} or {\"point\": \"blade_tip\", \"offset\": [0, 2, 0]}");
	}

	@Nullable
	private static EffectFile.Anchor.Point point(JsonElement value) {
		for (EffectFile.Anchor.Point point : EffectFile.Anchor.Point.values()) {
			if (value instanceof JsonPrimitive p && p.getAsString().equals(point.name().toLowerCase(Locale.ROOT))) return point;
		}
		return null;
	}

	@Nullable
	private EffectFile.Anchor.Moved moved(JsonObject json, String at) {
		Fields.unknownKeys(json, Set.of("point", "offset"), at, parser);
		EffectFile.Anchor.Point point = point(json.get("point"));
		if (point == null || point == EffectFile.Anchor.Point.ENTITY || point == EffectFile.Anchor.Point.CONTACT)
			return parser.fail(at + "point", "use \"hand\", \"blade_base\" or \"blade_tip\"");
		return new EffectFile.Anchor.Moved(point, numbers(json, at, "offset", FARTHEST_PIXELS, "pixels"));
	}

	private EffectFile.Anchor.Bone bone(JsonObject json, String at) {
		Fields.unknownKeys(json, Set.of("bone", "offset"), at, parser);
		String name = json.get("bone") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
		if (name.isEmpty()) parser.fail(at + "bone", "expected a bone name like \"right_arm\"");
		return new EffectFile.Anchor.Bone(name, numbers(json, at, "offset", FARTHEST_PIXELS, "pixels"));
	}

	private Vec3 numbers(JsonObject json, String at, String key, float max, String unit) {
		if (!json.has(key)) return Vec3.ZERO;
		if (!(json.get(key) instanceof JsonArray list) || list.size() != 3) {
			parser.fail(at + key, "expected a list of three numbers");
			return Vec3.ZERO;
		}
		double[] numbers = new double[3];
		for (int i = 0; i < 3; i++) {
			if (list.get(i) instanceof JsonPrimitive p && p.isNumber() && Math.abs(p.getAsDouble()) <= max) numbers[i] = p.getAsDouble();
			else parser.fail(at + key + "[" + i + "]", "expected a number of " + unit + " up to " + Text.format((double) max));
		}
		return new Vec3(numbers[0], numbers[1], numbers[2]);
	}

	private InteractionHand hand(JsonObject json, String at) {
		if (!json.has("hand")) return InteractionHand.MAIN_HAND;
		String hand = json.get("hand") instanceof JsonPrimitive p ? p.getAsString() : "";
		if (hand.equals("off")) return InteractionHand.OFF_HAND;
		if (!hand.equals("main")) parser.fail(at + "hand", "use \"main\" or \"off\"");
		return InteractionHand.MAIN_HAND;
	}

	private EffectFile.Blend blend(JsonObject json, String at, EffectFile.Blend fallback) {
		if (!json.has("blend")) return fallback;
		String blend = json.get("blend") instanceof JsonPrimitive p ? p.getAsString() : "";
		if (blend.equals("normal")) return EffectFile.Blend.NORMAL;
		if (!blend.equals("add")) parser.fail(at + "blend", "use \"add\" or \"normal\"");
		return EffectFile.Blend.ADD;
	}

	private EffectFile.Edge edge(JsonObject json, String at) {
		if (!json.has("edge")) return EffectFile.Edge.TRAILING;
		String edge = json.get("edge") instanceof JsonPrimitive p ? p.getAsString() : "";
		if (edge.equals("middle")) return EffectFile.Edge.MIDDLE;
		if (!edge.equals("trailing")) parser.fail(at + "edge", "use \"trailing\" or \"middle\"");
		return EffectFile.Edge.TRAILING;
	}

	private EffectFile.Hitstop hitstop(JsonObject json, String at) {
		Fields.unknownKeys(json, HITSTOP_KEYS, at, parser);
		return new EffectFile.Hitstop(seconds(json, at, "time", LONGEST), filter(json, at), number(json, at, "length", 0.06F, 0, 1),
			seconds(json, at, "jitter", 0.5F), who(json, at));
	}

	private EffectFile.Flash flash(JsonObject json, String at) {
		Fields.unknownKeys(json, FLASH_KEYS, at, parser);
		return new EffectFile.Flash(seconds(json, at, "time", LONGEST), filter(json, at), color(json, at, "color", 0xFFFFFF),
			number(json, at, "strength", 1, 0, 1),
			json.has("length") ? seconds(json, at, "length", LONGEST_KICK) : 0.15F, who(json, at));
	}

	private EffectFile.Camera camera(JsonObject json, String at) {
		Fields.unknownKeys(json, CAMERA_KEYS, at, parser);
		return new EffectFile.Camera(seconds(json, at, "time", LONGEST), filter(json, at),
			number(json, at, "shake", 0, 0, MoveParser.MAX_SHAKE), number(json, at, "punch", 0, -30, 30), number(json, at, "fov", 0, -0.5F, 0.5F),
			json.has("length") ? seconds(json, at, "length", LONGEST_KICK) : 0.25F, who(json, at));
	}

	@Nullable
	private EffectFile.Screen screen(JsonObject json, String at) {
		Fields.unknownKeys(json, SCREEN_KEYS, at, parser);
		EffectFile.Screen.Look look = named(EffectFile.Screen.Look.values(), json.get("look"));
		if (look == null) return parser.fail(at + "look", "use \"tint\", \"flash\", \"vignette\", \"texture\", \"bars\", \"desaturate\", \"blur\", "
			+ "\"radial_blur\", \"color_split\", \"distort\" or \"shader\"");
		boolean bars = look == EffectFile.Screen.Look.BARS, textured = look == EffectFile.Screen.Look.TEXTURE,
			shader = look == EffectFile.Screen.Look.SHADER, sized = look.maxSize() > 0;
		if (!textured && json.has("texture")) parser.fail(at + "texture", "only the texture look uses a texture");
		if (!sized && json.has("size")) parser.fail(at + "size", "only the bars, blur, radial_blur, color_split and distort looks use a size");
		if (bars && json.has("blend")) parser.fail(at + "blend", "bars don't blend");
		if (look.post() && json.has("color")) parser.fail(at + "color", "the " + look.name().toLowerCase(Locale.ROOT) + " look has no color");
		if (look.post() && json.has("blend")) parser.fail(at + "blend", "the " + look.name().toLowerCase(Locale.ROOT) + " look doesn't blend");
		if (look != EffectFile.Screen.Look.RADIAL_BLUR && json.has("center")) parser.fail(at + "center", "only the radial_blur look uses a center");
		if (look != EffectFile.Screen.Look.DISTORT && json.has("speed")) parser.fail(at + "speed", "only the distort look uses a speed");
		if (!shader && json.has("shader")) parser.fail(at + "shader", "only the shader look uses a shader");
		if (!shader && json.has("inputs")) parser.fail(at + "inputs", "only the shader look uses inputs");
		float fadeIn = seconds(json, at, "fade_in", LONGEST_SCREEN_FADE), length = seconds(json, at, "length", LONGEST),
			fadeOut = ranged(json, at, "fade_out", 0.3F, 0, LONGEST_SCREEN_FADE);
		checkLasts(fadeIn + length + fadeOut, at);
		return new EffectFile.Screen(seconds(json, at, "time", LONGEST), filter(json, at), look,
			color(json, at, "color", bars || look == EffectFile.Screen.Look.VIGNETTE ? 0 : 0xFFFFFF), number(json, at, "strength", 1, 0, 1),
			fadeIn, length, fadeOut, blend(json, at, look == EffectFile.Screen.Look.FLASH ? EffectFile.Blend.ADD : EffectFile.Blend.NORMAL),
			textured ? parser.id(json.get("texture"), at + "texture", ResourceLocation.DEFAULT_NAMESPACE) : null,
			sized ? ranged(json, at, "size", look.defaultSize(), 0, look.maxSize()) : 0,
			pair(json, at, "center", new Vec2(0.5F, 0.5F), 0, 1, "expected two numbers from 0 to 1 like [0.5, 0.5]"),
			ranged(json, at, "speed", 1, 0, FASTEST_WAVE),
			shader ? parser.id(json.get("shader"), at + "shader", ResourceLocation.DEFAULT_NAMESPACE) : null, inputs(json, at), who(json, at));
	}

	private Map<String, FormulaNumber> inputs(JsonObject json, String at) {
		Map<String, FormulaNumber> inputs = new LinkedHashMap<>();
		if (!json.has("inputs")) return inputs;
		if (!(json.get("inputs") instanceof JsonObject object) || object.size() > EffectFile.Screen.MAX_INPUTS) {
			parser.fail(at + "inputs", "expected up to " + EffectFile.Screen.MAX_INPUTS + " inputs like {\"Wobble\": 0.5}");
			return inputs;
		}
		object.entrySet().forEach(entry -> {
			String spot = at + "inputs." + entry.getKey();
			if (!entry.getKey().matches("\\w+")) parser.fail(spot, "name the input with letters, numbers and _ only");
			else if (entry.getKey().equals("Strength") || entry.getKey().equals("UcmTime")) parser.fail(spot, "UCM sets this one itself");
			else inputs.put(entry.getKey(), number(entry.getValue(), spot, -Float.MAX_VALUE, Float.MAX_VALUE));
		});
		return inputs;
	}

	@Nullable
	private EffectFile.EntityLook entity(JsonObject json, String at) {
		Fields.unknownKeys(json, ENTITY_KEYS, at, parser);
		EffectFile.EntityLook.Look look = named(EffectFile.EntityLook.Look.values(), json.get("look"));
		if (look == null) return parser.fail(at + "look", "use \"tint\", \"outline\", \"aura\", \"afterimage\", "
			+ "\"item_glow\", \"size\" or \"overlay\"");
		boolean aura = look == EffectFile.EntityLook.Look.AURA, afterimage = look == EffectFile.EntityLook.Look.AFTERIMAGE,
			itemGlow = look == EffectFile.EntityLook.Look.ITEM_GLOW, grows = look == EffectFile.EntityLook.Look.SIZE,
			overlay = look == EffectFile.EntityLook.Look.OVERLAY;
		if (grows && json.has("color")) parser.fail(at + "color", "the size look has no color");
		if (grows && !json.has("strength")) parser.fail(at + "strength", "the size look needs a strength, like 1.3");
		if (!aura && !afterimage && !overlay && json.has("blend")) parser.fail(at + "blend", "only the aura, afterimage and overlay looks blend");
		if (!aura && !itemGlow && !overlay && json.has("texture"))
			parser.fail(at + "texture", "only the aura, item_glow and overlay looks use a texture");
		if (!aura && !itemGlow && !overlay && json.has("scroll")) parser.fail(at + "scroll", "only the aura, item_glow and overlay looks scroll");
		if (overlay && !json.has("texture")) parser.fail(at + "texture", "the overlay look needs a texture from textures/overlays");
		if (!overlay && json.has("glow")) parser.fail(at + "glow", "only the overlay look uses glow");
		if (!overlay && json.has("shader")) parser.fail(at + "shader", "only the overlay look uses a shader");
		if (!overlay && json.has("inputs")) parser.fail(at + "inputs", "only the overlay look uses inputs");
		else if (json.has("inputs") && !json.has("shader")) parser.fail(at + "inputs", "give the layer a shader to use inputs");
		if (!aura && json.has("size")) parser.fail(at + "size", "only the aura look uses a size");
		if (!afterimage && json.has("every")) parser.fail(at + "every", "only the afterimage look uses every");
		if (!afterimage && json.has("linger")) parser.fail(at + "linger", "only the afterimage look uses linger");
		if (!itemGlow && json.has("hand")) parser.fail(at + "hand", "only the item_glow look uses a hand");
		if (json.has("pulse_depth") && !json.has("pulse")) parser.fail(at + "pulse_depth", "give the layer a pulse to use it");
		float fadeIn = seconds(json, at, "fade_in", LONGEST_SCREEN_FADE), length = seconds(json, at, "length", LONGEST),
			fadeOut = ranged(json, at, "fade_out", 0.3F, 0, LONGEST_SCREEN_FADE);
		checkLasts(fadeIn + length + fadeOut, at);
		return new EffectFile.EntityLook(seconds(json, at, "time", LONGEST), filter(json, at), look, color(json, at, "color", 0xFFFFFF),
			number(json, at, "strength", 1, grows ? 0.1F : 0, grows ? 4 : 1), fadeIn, length, fadeOut, ranged(json, at, "pulse", 0, 0, 10),
			ranged(json, at, "pulse_depth", 0.5F, 0, 1), blend(json, at, aura || overlay ? EffectFile.Blend.ADD : EffectFile.Blend.NORMAL),
			json.has("texture") ? parser.id(json.get("texture"), at + "texture", ResourceLocation.DEFAULT_NAMESPACE) : null,
			ranged(json, at, "size", 1, 0, 8),
			pair(json, at, "scroll", overlay ? Vec2.ZERO : new Vec2(0.2F, 0.2F), -FASTEST_SCROLL, FASTEST_SCROLL,
				"expected two numbers from -10 to 10 like [0.2, 0.4]"),
			ranged(json, at, "every", 0.08F, 0.02F, 1), ranged(json, at, "linger", 0.3F, 0.05F, 3),
			hand(json, at), overlay && !json.has("glow") || Fields.flag(json, "glow", false, at, parser),
			json.has("shader") ? parser.id(json.get("shader"), at + "shader", ResourceLocation.DEFAULT_NAMESPACE) : null,
			inputs(json, at), who(json, at));
	}

	@Nullable
	private EffectFile.World world(JsonObject json, String at) {
		Fields.unknownKeys(json, WORLD_KEYS, at, parser);
		EffectFile.World.Look look = named(EffectFile.World.Look.values(), json.get("look"));
		if (look == null) return parser.fail(at + "look", "use \"ring\", \"cracks\", \"decal\", \"debris\", \"beam\" or \"slash\"");
		for (String key : json.keySet()) {
			if (EffectFile.World.Look.ALL_KEYS.contains(key) && !look.takes(key))
				parser.fail(at + key, "the " + look.name().toLowerCase(Locale.ROOT) + " look doesn't use " + key);
		}
		boolean ring = look == EffectFile.World.Look.RING, decal = look == EffectFile.World.Look.DECAL, beam = look == EffectFile.World.Look.BEAM;
		boolean slash = look == EffectFile.World.Look.SLASH;
		if (beam && !json.has("to")) parser.fail(at + "to", "a beam needs its other end, like \"contact\"");
		String facing = json.get("facing") instanceof JsonPrimitive p ? p.getAsString() : "";
		if (json.has("facing") && !facing.equals("surface") && !facing.equals("camera")) parser.fail(at + "facing", "use \"surface\" or \"camera\"");
		EffectFile.Who endOn = named(new EffectFile.Who[]{EffectFile.Who.SELF, EffectFile.Who.SOURCE}, json.get("to_on"));
		if (json.has("to_on") && endOn == null) parser.fail(at + "to_on", "use \"self\" or \"source\"");
		EffectFile.World.Spin spin = EffectFile.World.Spin.RANDOM;
		float degrees = 0;
		if (json.has("turn")) {
			String turn = json.get("turn") instanceof JsonPrimitive p ? p.getAsString() : "";
			if (turn.equals("swing")) {
				spin = EffectFile.World.Spin.SWING;
				if (!values.defaults().keySet().containsAll(List.of("dir_x", "dir_y", "dir_z")))
					parser.fail(at + "turn", "declare dir_x, dir_y and dir_z under values to turn with the swing");
			} else if (!turn.equals("random")) {
				if (json.get("turn") instanceof JsonPrimitive p && p.isNumber() && Math.abs(p.getAsFloat()) <= 360) {
					spin = EffectFile.World.Spin.FIXED;
					degrees = p.getAsFloat();
				} else parser.fail(at + "turn", "use degrees from -360 to 360, \"random\" or \"swing\"");
			}
		}
		// a ring and a beam can do without one
		ResourceLocation texture = decal || json.has("texture")
			? parser.id(json.get("texture"), at + "texture", ResourceLocation.DEFAULT_NAMESPACE) : null;
		float fadeIn = seconds(json, at, "fade_in", LONGEST_SCREEN_FADE), length = seconds(json, at, "length", LONGEST),
			fadeOut = ranged(json, at, "fade_out", 0.3F, 0, LONGEST_FADE);
		checkLasts(fadeIn + length + fadeOut, at);
		int count = 1;
		if (json.has("count")) {
			if (json.get("count") instanceof JsonPrimitive p && Parser.whole(p) && p.getAsInt() >= 1 && p.getAsInt() <= 8) count = p.getAsInt();
			else parser.fail(at + "count", "expected a whole number from 1 to 8");
		}
		return new EffectFile.World(seconds(json, at, "time", LONGEST), filter(json, at), look,
			anchor(json, at, "anchor", EffectFile.Anchor.Point.ENTITY), hand(json, at), three(json, at, "offset", CustomParticle.MAX_PATH),
			number(json, at, "strength", 1, 0, 1), fadeIn, length, fadeOut, color(json, at, "color", 0xFFFFFF),
			blend(json, at, EffectFile.Blend.NORMAL), slash && !json.has("glow") || Fields.flag(json, "glow", false, at, parser), texture,
			// to is a radius on a ring and an anchor on a beam
			ranged(json, at, "from", 0, 0, 64), ring ? ranged(json, at, "to", 4, 0, 64) : 4,
			ranged(json, at, "width", beam ? 0.1F : slash ? 0.15F : 0.5F, 0.01F, beam ? 4 : 16), facing.equals("camera"),
			ranged(json, at, "radius", look == EffectFile.World.Look.DEBRIS ? 3 : 2, 0.5F, 8), ranged(json, at, "size", 1, 0.1F, 16), spin, degrees,
			ranged(json, at, "height", 0.5F, 0.05F, 3), beam ? anchor(json, at, "to", null) : null,
			endOn == null ? EffectFile.Who.SELF : endOn,
			ranged(json, at, "scroll", 0, -FASTEST_SCROLL, FASTEST_SCROLL), ranged(json, at, "jagged", 0, 0, 2),
			ranged(json, at, "every", 0.05F, 0.02F, 5), count);
	}

	private EffectFile.Text text(JsonObject json, String at) {
		Fields.unknownKeys(json, TEXT_KEYS, at, parser);
		String text = json.get("text") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
		if (text.isBlank() || text.length() > MAX_TEXT) parser.fail(at + "text", "expected up to " + MAX_TEXT + " letters like \"Hit!\" or \"-%s\"");
		int decimals = 0;
		if (json.has("decimals")) {
			if (json.get("decimals") instanceof JsonPrimitive p && Parser.whole(p) && p.getAsInt() >= 0 && p.getAsInt() <= 2) decimals = p.getAsInt();
			else parser.fail(at + "decimals", "expected 0, 1 or 2");
		}
		EffectFile.Who seenBy = named(EffectFile.Who.values(), json.get("seen_by"));
		if (json.has("seen_by") && seenBy == null && !new JsonPrimitive("everyone").equals(json.get("seen_by")))
			parser.fail(at + "seen_by", "use \"everyone\", \"self\", \"source\" or \"both\"");
		float length = json.has("length") ? seconds(json, at, "length", LONGEST_FADE) : 0.8F,
			fadeOut = ranged(json, at, "fade_out", 0.3F, 0, LONGEST_SCREEN_FADE);
		if (length + fadeOut == 0) parser.fail(at + "length", "length and fade_out can't both be 0, give one of them some time");
		return new EffectFile.Text(seconds(json, at, "time", LONGEST), filter(json, at), text,
			json.has("number") ? number(json.get("number"), at + "number", -Float.MAX_VALUE, Float.MAX_VALUE) : null, decimals,
			color(json, at, "color", 0xFFFFFF), ranged(json, at, "size", 0.3F, 0.05F, 4), anchor(json, at, "anchor", EffectFile.Anchor.Point.ENTITY),
			hand(json, at), three(json, at, "offset", CustomParticle.MAX_PATH), ranged(json, at, "rise", 0.6F, -10, 10),
			ranged(json, at, "spread", 0.2F, 0, 4), !json.has("pop") || Fields.flag(json, "pop", false, at, parser), length, fadeOut,
			Fields.flag(json, "through_walls", false, at, parser),
			!json.has("shadow") || Fields.flag(json, "shadow", false, at, parser), seenBy);
	}

	private Vec2 pair(JsonObject json, String at, String key, Vec2 fallback, float min, float max, String expected) {
		if (!json.has(key)) return fallback;
		if (json.get(key) instanceof JsonArray list && list.size() == 2
				&& list.get(0) instanceof JsonPrimitive x && x.isNumber() && x.getAsFloat() >= min && x.getAsFloat() <= max
				&& list.get(1) instanceof JsonPrimitive y && y.isNumber() && y.getAsFloat() >= min && y.getAsFloat() <= max) {
			return new Vec2(x.getAsFloat(), y.getAsFloat());
		}
		parser.fail(at + key, expected);
		return fallback;
	}

	private void checkLasts(float total, String at) {
		if (total == 0) parser.fail(at + "length", "fade_in, length and fade_out can't all be 0, give one of them some time");
	}

	@Nullable
	private static <E extends Enum<E>> E named(E[] options, @Nullable JsonElement value) {
		for (E option : options) {
			if (value instanceof JsonPrimitive p && p.getAsString().equals(option.name().toLowerCase(Locale.ROOT))) return option;
		}
		return null;
	}

	private EffectFile.Who who(JsonObject json, String at) {
		if (!json.has("who")) return EffectFile.Who.SELF;
		for (EffectFile.Who who : EffectFile.Who.values()) {
			if (json.get("who") instanceof JsonPrimitive p && p.getAsString().equals(who.name().toLowerCase(Locale.ROOT))) return who;
		}
		parser.fail(at + "who", "use \"self\", \"source\" or \"both\"");
		return EffectFile.Who.SELF;
	}

	private int color(JsonObject json, String at, String key, int fallback) {
		return json.has(key) ? color(json.get(key), at + key, fallback) : fallback;
	}

	private int color(JsonElement json, String at, int fallback) {
		if (json instanceof JsonPrimitive p && p.getAsString().matches("#[0-9a-fA-F]{6}")) return Integer.parseInt(p.getAsString().substring(1), 16);
		parser.fail(at, "expected a color like \"#ff8000\"");
		return fallback;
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
			else if (materials != null && !(weapon ? materials.items().contains(id) : materials.entities().contains(id) || materials.blocks().contains(id))) parser.fail(at + key, missing(id, weapon));
			else ids.add(id);
		}
		if (value instanceof JsonArray array && array.isEmpty()) parser.fail(at + key, "expected at least one material");
		return ids;
	}

	private String missing(ResourceLocation id, boolean weapon) {
		if (weapon && materials.entities().contains(id)) return "'" + id + "' is an entity material, it can't be a weapon";
		if (weapon && materials.blocks().contains(id)) return "'" + id + "' is a block material, it can't be a weapon";
		if (!weapon && materials.items().contains(id)) return "'" + id + "' is an item material, it can't be what was hit";
		return "no " + (weapon ? "item" : "entity type or block") + " tag backs the material '" + id + "'";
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

	private float seconds(JsonObject json, String at, String key, float max) {
		return ranged(json, at, key, 0, 0, max);
	}

	private float ranged(JsonObject json, String at, String key, float fallback, float min, float max) {
		if (!json.has(key)) return fallback;
		if (json.get(key) instanceof JsonPrimitive p && p.isNumber() && p.getAsFloat() >= min && p.getAsFloat() <= max) return p.getAsFloat();
		parser.fail(at + key, "expected a number from " + Text.format((double) min) + " to " + Text.format((double) max));
		return fallback;
	}

	@Nullable
	private FormulaNumber number(JsonElement json, String at, float min, float max) {
		return FormulaNumber.parse(json, at, min, max, formula -> EffectFile.refusal(formula,
			name -> EffectLife.BUILT_IN.contains(name) || values.defaults().containsKey(name) || values.broken().contains(name)), file, parser);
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
