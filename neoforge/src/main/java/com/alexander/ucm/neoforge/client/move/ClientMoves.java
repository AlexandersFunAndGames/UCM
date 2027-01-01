package com.alexander.ucm.neoforge.client.move;

import com.alexander.ucm.move.Moves;
import com.alexander.ucm.neoforge.client.editor.anim.PreviewPlayer;
import com.alexander.ucm.neoforge.compat.irons_artifice.GunModels;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.DynamicOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

public final class ClientMoves {
	private static Moves moves = Moves.EMPTY;
	private static boolean drags;

	// the server only sends files that loaded, so references are already checked
	public static void load(Map<ResourceLocation, String> files, DynamicOps<JsonElement> ops) {
		Map<ResourceLocation, JsonElement> json = new HashMap<>();
		files.forEach((file, text) -> json.put(file, JsonParser.parseString(text)));
		moves = Moves.load(json, id -> null, id -> null, ops, new ArrayList<>());
		drags = moves.weapons().stream().anyMatch(weapon -> weapon.drag() != null);
		if (ModList.get().isLoaded("irons_artifice")) GunModels.reset();
	}

	public static boolean anyDrags() {
		return drags;
	}

	public static Moves moves() {
		return moves;
	}

	public static Moves moves(LivingEntity holder) {
		return holder instanceof PreviewPlayer preview ? preview.moves() : moves;
	}

	public static void reset() {
		moves = Moves.EMPTY;
		drags = false;
	}

	private ClientMoves() {
	}
}
