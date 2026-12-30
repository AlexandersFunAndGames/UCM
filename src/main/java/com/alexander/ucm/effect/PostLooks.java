package com.alexander.ucm.effect;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class PostLooks {
	private static final int MOST_SHADERS = 4;
	private static final List<EffectFile.Screen.Look> ORDER = List.of(EffectFile.Screen.Look.DISTORT, EffectFile.Screen.Look.RADIAL_BLUR,
		EffectFile.Screen.Look.BLUR, EffectFile.Screen.Look.COLOR_SPLIT, EffectFile.Screen.Look.DESATURATE);

	// source is whatever the caller needs back for the one that runs
	public record Running<T>(EffectFile.Screen layer, float amount, T source) {
	}

	// running comes in start order, the result in the order to run them
	public static <T> List<Running<T>> pick(List<Running<T>> running) {
		Map<EffectFile.Screen.Look, Running<T>> looks = new EnumMap<>(EffectFile.Screen.Look.class);
		Map<ResourceLocation, Running<T>> shaders = new LinkedHashMap<>();
		for (Running<T> next : running) {
			EffectFile.Screen.Look look = next.layer.look();
			if (next.amount <= 0 || !look.post()) continue;
			if (look == EffectFile.Screen.Look.SHADER) shaders.merge(next.layer.shader(), next, PostLooks::stronger);
			else looks.merge(look, next, PostLooks::stronger);
		}
		List<Running<T>> picked = new ArrayList<>();
		for (EffectFile.Screen.Look look : ORDER) {
			if (looks.containsKey(look)) picked.add(looks.get(look));
		}
		List<Running<T>> packs = List.copyOf(shaders.values());
		picked.addAll(packs.subList(Math.max(0, packs.size() - MOST_SHADERS), packs.size()));
		return picked;
	}

	private static <T> Running<T> stronger(Running<T> first, Running<T> second) {
		return second.amount > first.amount ? second : first;
	}

	private PostLooks() {
	}
}
