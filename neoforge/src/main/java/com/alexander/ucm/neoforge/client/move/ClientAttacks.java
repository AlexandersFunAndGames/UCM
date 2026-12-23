package com.alexander.ucm.neoforge.client.move;

import com.alexander.ucm.attack.Attacks;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

public final class ClientAttacks {
	private static Attacks attacks = Attacks.load(Map.of(), null);

	public static void load(Map<ResourceLocation, String> files, HolderLookup.Provider registries) {
		Map<ResourceLocation, JsonElement> json = new HashMap<>();
		files.forEach((file, text) -> json.put(file, JsonParser.parseString(text)));
		attacks = Attacks.load(json, registries);
	}

	public static Attacks attacks() {
		return attacks;
	}

	public static void reset() {
		attacks = Attacks.load(Map.of(), null);
	}

	private ClientAttacks() {
	}
}
