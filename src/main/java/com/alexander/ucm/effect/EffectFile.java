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
	}

	// source is null for the entity's own
	public record Sound(float time, List<Choice> sounds, FormulaNumber volume, FormulaNumber pitch, float pitchSpread, @Nullable SoundSource source,
			boolean follow, boolean loop, float fadeIn, float fadeOut) implements Layer {
	}

	public record Choice(ResourceLocation sound, int weight) {
	}

	// custom is a particle file, otherwise a simple particle type
	public record Particles(float time, ResourceLocation particle, boolean custom, FormulaNumber count, Three offset, Three spread, Three motion,
			boolean follow, float every, float until, Map<String, FormulaNumber> values) implements Layer {
	}

	public static Map<ResourceLocation, EffectFile> load(Map<ResourceLocation, JsonElement> files, Map<ResourceLocation, ParticleFile> particles,
		Set<ResourceLocation> particleFiles, Function<ResourceLocation, Parser> parsers) {
		Map<ResourceLocation, EffectFile> effects = new TreeMap<>();
		new TreeMap<>(files).forEach((file, json) -> {
			EffectFile effect = EffectParser.parse(file, json, particles, particleFiles, parsers.apply(file));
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
