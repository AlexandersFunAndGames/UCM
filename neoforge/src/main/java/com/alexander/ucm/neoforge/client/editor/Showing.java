package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.editor.model.Slot;
import com.alexander.ucm.neoforge.EditorClient;
import com.google.common.base.Suppliers;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

public record Showing(boolean script, String open, Supplier<String> text, boolean unsaved, boolean blocks, List<String> entities, List<Slot> onStart, BooleanSupplier plays, String asking, List<EditorPacks.Pack> packs, @Nullable Motion motion) {
	public Showing {
		text = Suppliers.memoize(text::get);
	}

	static List<String> entities(@Nullable ScriptFile file) {
		JsonElement entities = file == null ? null : file.header().get("entities");
		if (entities instanceof JsonPrimitive one) return List.of(one.getAsString());
		return entities instanceof JsonArray list ? list.asList().stream().filter(JsonElement::isJsonPrimitive).map(JsonElement::getAsString).toList() : List.of();
	}

	static List<Slot> onStart(@Nullable ScriptFile file) {
		return file != null && file.find("start") instanceof Slot.ListOf list ? List.copyOf(list.items()) : List.of();
	}

	static boolean plays(@Nullable JsonElement json) {
		if (json instanceof JsonArray list) return list.asList().stream().anyMatch(Showing::plays);
		if (!(json instanceof JsonObject block)) return false;
		if (block.get("type") instanceof JsonPrimitive type && type.getAsString().endsWith("play_animation") && block.get("animation") instanceof JsonPrimitive id && !id.getAsString().isEmpty()) return true;
		return block.asMap().values().stream().anyMatch(Showing::plays);
	}

	boolean goal() {
		return isIn("goals/");
	}

	boolean event() {
		return isIn("events/");
	}

	boolean animation() {
		return motion != null && isIn("animations/");
	}

	private boolean isIn(String folder) {
		return packs.stream().anyMatch(pack -> pack.id().equals(EditorClient.pack) && open.startsWith(pack.namespace() + ":" + folder));
	}

	boolean saved() {
		return !unsaved && EditorClient.files.stream().anyMatch(file -> file.id().equals(open));
	}
}
