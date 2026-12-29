package com.alexander.ucm.effect;

import com.alexander.ucm.anim.AnimationValues;
import com.alexander.ucm.anim.molang.FormulaNumber;
import com.alexander.ucm.anim.molang.FormulaNumber.Three;
import com.alexander.ucm.particle.ParticleFile;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

// times are in seconds
public record EffectFile(ResourceLocation file, JsonObject json, List<Layer> layers, AnimationValues values) {
	public static final String EFFECTS = "effects/";

	public sealed interface Layer {
		float time();

		Filter filter();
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

	// source is null for the entity's own
	public record Sound(float time, Filter filter, List<Choice> sounds, FormulaNumber volume, FormulaNumber pitch, float pitchSpread, @Nullable SoundSource source,
			boolean follow, boolean loop, float fadeIn, float fadeOut) implements Layer {
	}

	public record Choice(ResourceLocation sound, int weight) {
	}

	// custom is a particle file, otherwise a simple particle type
	public record Particles(float time, Filter filter, ResourceLocation particle, boolean custom, FormulaNumber count, Three offset, Three spread, Three motion,
			boolean follow, float every, float until, Map<String, FormulaNumber> values) implements Layer {
	}

	public record Hitstop(float time, Filter filter, FormulaNumber length, float jitter, Who who) implements Layer {
	}

	// color is 0xRRGGBB
	public record Flash(float time, Filter filter, int color, FormulaNumber strength, float length, Who who) implements Layer {
	}

	public record Camera(float time, Filter filter, FormulaNumber shake, FormulaNumber punch, FormulaNumber fov, float length, Who who)
			implements Layer {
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

	// why an effect isn't there, files are the ones that exist
	public static String unknown(ResourceLocation id, Set<ResourceLocation> files) {
		if (files.contains(id.withPrefix(EFFECTS))) return "plays " + id + ", which failed to load";
		return "unknown effect '" + id + "', declare it in data/" + id.getNamespace() + "/ucm/effects/" + id.getPath() + ".json";
	}

	public ResourceLocation id() {
		return file.withPath(file.getPath().substring(EFFECTS.length()));
	}
}
