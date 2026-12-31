package com.alexander.ucm.effect;

import com.alexander.ucm.anim.AnimationValues;
import com.alexander.ucm.anim.molang.FormulaNumber;
import com.alexander.ucm.anim.molang.FormulaNumber.Three;
import com.alexander.ucm.anim.molang.Molang;
import com.alexander.ucm.particle.ParticleFile;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

// times are in seconds
public record EffectFile(ResourceLocation file, JsonObject json, List<Layer> layers, AnimationValues values) {
	public static final String EFFECTS = "effects/";

	public sealed interface Layer {
		float time();

		Filter filter();
	}

	// layers that fade in, stay and fade out
	public sealed interface Fading extends Layer {
		FormulaNumber strength();

		float fadeIn();

		float length();

		float fadeOut();

		// age and stoppedAt count from the layer's start, stoppedAt is infinity while it runs
		default float envelope(float age, boolean held, float stoppedAt) {
			if (age > stoppedAt) return envelope(stoppedAt, held, Float.POSITIVE_INFINITY) * left(age - stoppedAt);
			if (age < 0) return 0;
			float end = held && length() == 0 ? Float.POSITIVE_INFINITY : fadeIn() + length();
			if (age >= end) return left(age - end);
			return age < fadeIn() ? age / fadeIn() : 1;
		}

		private float left(float since) {
			return since < fadeOut() ? 1 - since / fadeOut() : 0;
		}
	}

	// which materials a layer is for, empty means any
	public record Filter(Set<ResourceLocation> material, Set<ResourceLocation> exceptMaterial, Set<ResourceLocation> weapon,
			Set<ResourceLocation> exceptWeapon) {
		public boolean plays(@Nullable ResourceLocation target, @Nullable ResourceLocation used) {
			return passes(material, exceptMaterial, target) && passes(weapon, exceptWeapon, used);
		}

		public boolean empty() {
			return material.isEmpty() && exceptMaterial.isEmpty() && weapon.isEmpty() && exceptWeapon.isEmpty();
		}

		private static boolean passes(Set<ResourceLocation> only, Set<ResourceLocation> except, @Nullable ResourceLocation id) {
			// Set.of throws on contains(null)
			if (id == null) return only.isEmpty();
			return (only.isEmpty() || only.contains(id)) && !except.contains(id);
		}
	}

	// whose body or view it is about, source is the attacker
	public enum Who {
		SELF, SOURCE, BOTH
	}

	// where on the entity, hand and blade are about the item in the layer's hand. contact is where a blade touched
	public sealed interface Anchor {
		enum Point implements Anchor {
			ENTITY, HAND, BLADE_BASE, BLADE_TIP, CONTACT
		}

		// offset is in pixels, in the bone's own space
		record Bone(String name, Vec3 offset) implements Anchor {
		}

		// pixels in the held item's model space, the arm's with an empty hand. never for the entity
		record Moved(Point point, Vec3 offset) implements Anchor {
		}
	}

	public enum Blend {
		ADD, NORMAL
	}

	// where a trail leaves the held item, its outline or its middle line
	public enum Edge {
		TRAILING, MIDDLE
	}

	// source is null for the entity's own
	public record Sound(float time, Filter filter, List<Choice> sounds, FormulaNumber volume, FormulaNumber pitch, float pitchSpread, @Nullable SoundSource source,
			boolean follow, boolean loop, float fadeIn, float fadeOut) implements Layer {
	}

	public record Choice(ResourceLocation sound, int weight) {
	}

	// custom is a particle file, otherwise a vanilla type, block ones need the touched block
	public record Particles(float time, Filter filter, ResourceLocation particle, boolean custom, boolean block, FormulaNumber count, Anchor anchor, InteractionHand hand,
			Three offset, Three spread, Three motion, boolean follow, float every, float until, Map<String, FormulaNumber> values) implements Layer {
	}

	// a Photon fx. offset is in blocks in the turned frame, rotation in degrees. turn is null when the file doesn't give one
	public record PhotonFx(float time, Filter filter, ResourceLocation fx, Anchor anchor, InteractionHand hand, Three offset, Vec3 rotation,
			FormulaNumber scale, FormulaNumber speed, boolean follow, @Nullable Turn turn, float length) implements Layer {
	}

	// what a Photon fx is lined up with
	public enum Turn {
		NONE, ENTITY, LOOK, SWING, BLADE;

		// swing and blade are null when there is none, then it faces the body
		public Quaternionf rotation(float yaw, Vec3 look, @Nullable Vec3 swing, @Nullable Vec3 blade, Vec3 degrees) {
			// +X is forward for Photon
			Quaternionf turned = new Quaternionf().rotationY((-90 - yaw) * Mth.DEG_TO_RAD);
			Vec3 along = this == LOOK ? look : this == SWING ? swing : null;
			if (this == NONE) turned.identity();
			else if (along != null) turned = along(along, turned);
			else if (this == BLADE && blade != null) turned.premul(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), blade.toVector3f()));
			return turned.rotateXYZ((float) degrees.x * Mth.DEG_TO_RAD, (float) degrees.y * Mth.DEG_TO_RAD, (float) degrees.z * Mth.DEG_TO_RAD);
		}

		// straight up or down has no heading of its own, so it keeps the body's
		private static Quaternionf along(Vec3 way, Quaternionf body) {
			double flat = way.horizontalDistance();
			if (flat > 0) body.rotationY((float) Mth.atan2(-way.z, way.x));
			return body.rotateZ((float) Mth.atan2(way.y, flat));
		}
	}

	// colors are 0xRRGGBB, color at the new end, ramp goes from the from side to the to side. texture is a sprite like a particle file's
	// a streak above 0 is that wide and follows from alone, to is the same anchor then
	public record Trail(float time, Filter filter, float length, Anchor from, Anchor to, InteractionHand hand, int color, int endColor,
			FormulaNumber alpha, float linger, float width, float taper, @Nullable ResourceLocation texture, Blend blend, boolean glow, Edge edge,
			List<Integer> ramp, float rim, int rimColor, float solid, float ragged, float grain, float out, float streak, boolean ground) implements Layer {
	}

	public record Hitstop(float time, Filter filter, FormulaNumber length, float jitter, Who who) implements Layer {
	}

	// color is 0xRRGGBB
	public record Flash(float time, Filter filter, int color, FormulaNumber strength, float length, Who who) implements Layer {
	}

	public record Camera(float time, Filter filter, FormulaNumber shake, FormulaNumber punch, FormulaNumber fov, float length, Who who)
			implements Layer {
	}

	// color is 0xRRGGBB, size is a part of the view, center counts from the top left
	public record Screen(float time, Filter filter, Look look, int color, FormulaNumber strength, float fadeIn, float length, float fadeOut,
			Blend blend, @Nullable ResourceLocation texture, float size, Vec2 center, float speed, @Nullable ResourceLocation shader,
			Map<String, FormulaNumber> inputs, Who who) implements Fading {
		public static final int MAX_INPUTS = 8;

		public enum Look {
			TINT, FLASH, VIGNETTE, TEXTURE, BARS(0.12F, 0.5F), DESATURATE, BLUR(0.01F, 0.05F), RADIAL_BLUR(0.08F, 0.5F), COLOR_SPLIT(0.004F, 0.05F),
			DISTORT(0.02F, 0.1F), SHADER;

			private final float defaultSize, maxSize;

			Look() {
				this(0, 0);
			}

			Look(float defaultSize, float maxSize) {
				this.defaultSize = defaultSize;
				this.maxSize = maxSize;
			}

			public float defaultSize() {
				return defaultSize;
			}

			// 0 when the look has no size
			public float maxSize() {
				return maxSize;
			}

			// changes the picture of the world instead of drawing over it
			public boolean post() {
				return compareTo(DESATURATE) >= 0;
			}
		}
	}

	// size is how far the aura stands off the model in pixels, scroll is in texture widths per second
	// glow, shader and inputs are for overlay
	public record EntityLook(float time, Filter filter, Look look, int color, FormulaNumber strength, float fadeIn, float length, float fadeOut,
			float pulse, float pulseDepth, Blend blend, @Nullable ResourceLocation texture, float size, Vec2 scroll, float every, float linger,
			InteractionHand hand, boolean glow, @Nullable ResourceLocation shader, Map<String, FormulaNumber> inputs, Who who) implements Fading {
		public enum Look {
			TINT, OUTLINE, AURA, AFTERIMAGE, ITEM_GLOW, SIZE, OVERLAY
		}

		// what the strength is multiplied by, pulse is in beats per second
		public static float pulse(float age, float pulse, float depth) {
			return 1 - depth * (1 - Mth.cos(age * pulse * Mth.TWO_PI)) / 2;
		}
	}

	// a mark or shape drawn in the level where the effect plays. colors are 0xRRGGBB, widths, sizes, radii and height are in blocks
	// each look only reads its own fields, the rest hold their defaults. from and to are the ring's radius, end is the beam's far end
	public record World(float time, Filter filter, Look look, Anchor anchor, InteractionHand hand, Three offset, FormulaNumber strength, float fadeIn,
			float length, float fadeOut, int color, Blend blend, boolean glow, @Nullable ResourceLocation texture, float from, float to, float width,
			boolean facesCamera, float radius, float size, Spin spin, float degrees, float height, @Nullable Anchor end, Who endOn, float scroll,
			float jagged, float every, int count) implements Fading {
		public enum Look {
			RING("fade_in", "color", "blend", "glow", "texture", "from", "to", "width", "facing"),
			CRACKS("fade_in", "radius"),
			DECAL("fade_in", "color", "blend", "glow", "texture", "size", "turn"),
			DEBRIS("glow", "radius", "height"),
			BEAM("fade_in", "color", "blend", "glow", "texture", "to", "width", "to_on", "scroll", "jagged", "every"),
			SLASH("fade_in", "color", "blend", "glow", "texture", "size", "turn", "width", "count");

			public static final Set<String> ALL_KEYS = Stream.of(values()).flatMap(look -> look.keys.stream()).collect(Collectors.toUnmodifiableSet());

			// the keys only some looks have
			private final Set<String> keys;

			Look(String... keys) {
				this.keys = Set.of(keys);
			}

			public boolean takes(String key) {
				return keys.contains(key);
			}
		}

		// how a decal is turned, degrees only counts for fixed
		public enum Spin {
			FIXED, RANDOM, SWING
		}
	}

	// words in the world that face the camera, number goes where the text has %s. null seenBy is everyone
	public record Text(float time, Filter filter, String text, @Nullable FormulaNumber number, int decimals, int color, float size, Anchor anchor,
			InteractionHand hand, Three offset, float rise, float spread, boolean pop, float length, float fadeOut, boolean throughWalls, boolean shadow,
			@Nullable Who seenBy) implements Layer {
	}

	// a type an addon adds, data is what its reader made of the layer
	public record Custom(float time, Filter filter, ResourceLocation type, Object data) implements Layer {
	}

	public static Map<ResourceLocation, EffectFile> load(Map<ResourceLocation, JsonElement> files, Map<ResourceLocation, ParticleFile> particles,
		Set<ResourceLocation> particleFiles, @Nullable Materials.Known materials, Function<ResourceLocation, Parser> parsers) {
		Map<ResourceLocation, EffectFile> effects = new TreeMap<>();
		new TreeMap<>(files).forEach((file, json) -> {
			EffectFile effect = EffectParser.parse(file, json, particles, particleFiles, materials, parsers.apply(file));
			if (effect != null) effects.put(effect.id(), effect);
		});
		return effects;
	}

	// parsed the way a client parses what the server sends, null with the errors filled
	@Nullable
	public static EffectFile preview(ResourceLocation file, JsonElement json, Map<ResourceLocation, ParticleFile> particles, List<LoadError> errors) {
		return EffectParser.parse(file, json, particles, particles.keySet(), null, new Parser(file, errors));
	}

	// what its formulas can read, built in names first
	public static Set<String> readable(Set<String> declared) {
		Set<String> names = new LinkedHashSet<>(EffectLife.BUILT_IN.stream().sorted().toList());
		names.addAll(declared);
		return names;
	}

	@Nullable
	public static String refusal(Molang formula, Predicate<String> readable) {
		return formula.refusal(readable, "effects only read values. Pass it in as a value instead", "v.age or v.random_1 to v.random_4");
	}

	// seconds Play in World holds the effect for, 0 plays it once
	public float previewHold() {
		// these only show or make sense while the effect is held
		boolean held = layers.stream().anyMatch(layer -> layer instanceof Trail trail && trail.length() == 0
			|| layer instanceof Sound sound && sound.loop()
			|| layer instanceof Particles particles && particles.every() > 0 && particles.until() == 0
			|| layer instanceof Fading fading && fading.length() == 0);
		if (!held) return 0;
		float last = 0;
		for (Layer layer : layers) {
			last = Math.max(last, layer.time());
			if (layer instanceof Fading fading) last = Math.max(last, layer.time() + fading.fadeIn() + fading.length());
			if (layer instanceof Trail trail) last = Math.max(last, trail.time() + trail.length());
			if (layer instanceof Particles particles) last = Math.max(last, particles.until());
		}
		// long enough to see the last one start
		return Math.max(3, last + 1);
	}

	// the ones with a BlockParticleOption
	public static boolean blockParticle(ParticleType<?> type) {
		return type == ParticleTypes.BLOCK || type == ParticleTypes.BLOCK_MARKER || type == ParticleTypes.FALLING_DUST || type == ParticleTypes.DUST_PILLAR;
	}

	// why an effect isn't there, files are the ones that exist
	public static String unknown(ResourceLocation id, Set<ResourceLocation> files) {
		if (files.contains(id.withPrefix(EFFECTS))) return "plays " + id + ", which failed to load";
		return "unknown effect '" + id + "', declare it in data/" + id.getNamespace() + "/ucm/effects/" + id.getPath() + ".json";
	}

	public ResourceLocation id() {
		return file.withPath(file.getPath().substring(EFFECTS.length()));
	}
}
