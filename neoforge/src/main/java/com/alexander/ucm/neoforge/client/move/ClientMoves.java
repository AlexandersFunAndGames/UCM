package com.alexander.ucm.neoforge.client.move;

import com.alexander.ucm.move.Moves;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

public final class ClientMoves {
	private static Moves moves = Moves.EMPTY;

	// the server only sends files that loaded, so references are already checked
	public static void load(Map<ResourceLocation, String> files) {
		Map<ResourceLocation, JsonElement> json = new HashMap<>();
		files.forEach((file, text) -> json.put(file, JsonParser.parseString(text)));
		moves = Moves.load(json, id -> true, id -> Map.of(), new ArrayList<>());
	}

	public static Moves moves() {
		return moves;
	}

	public static void reset() {
		moves = Moves.EMPTY;
	}

	private ClientMoves() {
	}
}
