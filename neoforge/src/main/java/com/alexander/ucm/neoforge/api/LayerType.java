package com.alexander.ucm.neoforge.api;

import com.alexander.ucm.effect.LayerTypes;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

/** Reads one layer of an addon's type in an effect file. */
@FunctionalInterface
public interface LayerType {
	/** Json holds the layer's own keys. Report what's wrong to errors and return anything your player needs. */
	Object read(JsonObject json, Errors errors);

	/** Adds a layer type to effect files. Call it during mod setup on both sides, the type needs your namespace. */
	static void register(ResourceLocation type, LayerType reader) {
		LayerTypes.register(type, (json, errors) -> reader.read(json, errors::accept));
	}
}
