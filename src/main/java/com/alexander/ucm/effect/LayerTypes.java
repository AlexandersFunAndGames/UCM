package com.alexander.ucm.effect;

import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;

// the effect layer types addons add, a reader gets the layer's own keys and reports errors by key
public final class LayerTypes {
	// mods set up in parallel
	private static final Map<ResourceLocation, BiFunction<JsonObject, BiConsumer<String, String>, Object>> readers = new ConcurrentHashMap<>();

	public static void register(ResourceLocation type, BiFunction<JsonObject, BiConsumer<String, String>, Object> reader) {
		if (readers.putIfAbsent(type, reader) != null) throw new IllegalStateException("layer type " + type + " is already registered");
	}

	@Nullable
	static BiFunction<JsonObject, BiConsumer<String, String>, Object> reader(ResourceLocation type) {
		return readers.get(type);
	}
}
