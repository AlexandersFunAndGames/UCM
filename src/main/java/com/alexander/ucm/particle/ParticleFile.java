package com.alexander.ucm.particle;

import com.alexander.ucm.anim.AnimationValues;
import com.alexander.ucm.anim.molang.FormulaNumber;
import com.alexander.ucm.anim.molang.FormulaNumber.Three;
import com.alexander.ucm.anim.molang.Molang;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

// seconds and blocks, the ends are null when nothing fades
public record ParticleFile(ResourceLocation file, JsonObject json, ResourceLocation texture, Three motion, FormulaNumber speedSpread,
		FormulaNumber gravity, FormulaNumber drag, @Nullable Three acceleration, @Nullable Three path,
		FormulaNumber lifetime, FormulaNumber lifetimeSpread, FormulaNumber size, @Nullable FormulaNumber sizeEnd,
		Three color, @Nullable Three colorEnd, FormulaNumber opacity, @Nullable FormulaNumber opacityEnd, FormulaNumber spin, FormulaNumber frameTime,
		boolean glow, Collide collide, FormulaNumber bounciness, Face face, @Nullable Trail trail, @Nullable End onEnd, AnimationValues values, boolean formulas) {
	public static final String PARTICLES = "particles/";

	public enum Collide {
		NONE, STOP, BOUNCE, VANISH
	}

	public enum Face {
		CAMERA, MOTION, GROUND
	}

	public record Trail(ResourceLocation particle, FormulaNumber every) {
	}

	public record End(ResourceLocation particle, FormulaNumber count) {
	}

	// what its formulas can read, built in names first
	public static Set<String> readable(Set<String> declared) {
		Set<String> names = new LinkedHashSet<>(ParticleLife.BUILT_IN.stream().sorted().toList());
		names.addAll(declared);
		return names;
	}

	@Nullable
	public static String refusal(Molang formula, Predicate<String> readable) {
		return formula.refusal(readable, "a particle has no entity. Pass it in as a value instead", "v.age, v.life or v.random_1 to v.random_4");
	}

	public static Map<ResourceLocation, ParticleFile> load(Map<ResourceLocation, JsonElement> files, Function<ResourceLocation, Parser> parsers) {
		Map<ResourceLocation, ParticleFile> particles = new TreeMap<>();
		new TreeMap<>(files).forEach((file, json) -> {
			ParticleFile particle = ParticleParser.parse(file, json, parsers.apply(file));
			if (particle != null) particles.put(particle.id(), particle);
		});
		Map<ResourceLocation, List<ParticleFile>> circles = new HashMap<>();
		particles.forEach((id, particle) -> {
			List<ParticleFile> way = new ArrayList<>();
			if (particle.leadsTo(id, particles, new HashSet<>(), way)) circles.put(id, way);
		});
		circles.forEach((id, way) -> {
			ParticleFile particle = particles.remove(id);
			ResourceLocation next = way.size() == 1 ? id : way.get(1).id();
			String at = particle.spawns().entrySet().stream().filter(entry -> entry.getValue().equals(next)).findFirst().orElseThrow().getKey();
			String names = way.stream().map(step -> step.file + " -> ").collect(Collectors.joining());
			parsers.apply(particle.file).fail(at, "this would spawn particles forever, it comes back to itself: " + names + particle.file);
		});
		boolean dropped = true;
		while (dropped) dropped = particles.values().removeIf(particle -> !particle.checkSpawns(particles, files.keySet(), parsers));
		return particles;
	}

	// why a particle isn't there, files are the ones that exist
	public static String unknown(ResourceLocation id, Set<ResourceLocation> files) {
		if (files.contains(id.withPrefix(PARTICLES))) return "spawns " + id + ", which failed to load";
		return "unknown custom particle '" + id + "', declare it in data/" + id.getNamespace() + "/ucm/particles/" + id.getPath() + ".json";
	}

	public ResourceLocation id() {
		return file.withPath(file.getPath().substring(PARTICLES.length()));
	}

	public boolean fades() {
		return formulas || sizeEnd != null || colorEnd != null || opacityEnd != null;
	}

	private Map<String, ResourceLocation> spawns() {
		Map<String, ResourceLocation> spawns = new LinkedHashMap<>();
		if (trail != null) spawns.put("trail.particle", trail.particle);
		if (onEnd != null) spawns.put("on_end.particle", onEnd.particle);
		return spawns;
	}

	private boolean leadsTo(ResourceLocation goal, Map<ResourceLocation, ParticleFile> particles, Set<ResourceLocation> seen, List<ParticleFile> way) {
		way.add(this);
		for (ResourceLocation next : spawns().values()) {
			if (next.equals(goal)) return true;
			ParticleFile child = particles.get(next);
			if (child != null && seen.add(next) && child.leadsTo(goal, particles, seen, way)) return true;
		}
		way.removeLast();
		return false;
	}

	private boolean checkSpawns(Map<ResourceLocation, ParticleFile> particles, Set<ResourceLocation> files, Function<ResourceLocation, Parser> parsers) {
		for (Map.Entry<String, ResourceLocation> entry : spawns().entrySet()) {
			ResourceLocation id = entry.getValue();
			if (particles.containsKey(id)) continue;
			parsers.apply(file).fail(entry.getKey(), unknown(id, files));
			return false;
		}
		return true;
	}
}
