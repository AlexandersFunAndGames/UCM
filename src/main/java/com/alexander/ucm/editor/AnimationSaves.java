package com.alexander.ucm.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.data.Scripts;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.Resource;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

// animation files are changed in place, several clips share one
final class AnimationSaves {
	// Blockbench may have saved other animations in the meantime
	// base "" overwrites, "null" means a new animation
	static EditorFiles.Written animation(MinecraftServer server, String pack, EditorFiles.Edit edit) {
		String name = edit.name(), base = edit.base();
		JsonObject empty = new JsonObject();
		empty.addProperty("format_version", "1.8.0");
		empty.add("animations", new JsonObject());
		return change(server, pack, edit.id(), EditorFiles.ANIMATIONS, base.equals("null") ? empty : null, (file, source, root) -> {
			JsonElement animation = JsonParser.parseString(edit.json());
			if (!(source.get("animations") instanceof JsonObject from) || !(root.get("animations") instanceof JsonObject to)
				|| !from.has(name) && !to.has(name) && !base.equals("null")
				|| Animations.parse(file, name, animation, new ArrayList<>(), Scripts.current().queries().keySet()) == null) return "ucm.editor.bad_animation";
			// the game skips a second animation with the same id
			if (!from.has(name) && !to.has(name)
				&& Scripts.current().animation(Animations.parse(file, name, animation).id()) != null) return "ucm.editor.name_taken";
			JsonElement replaced = to.has(name) ? to.get(name) : from.has(name) ? from.get(name) : JsonNull.INSTANCE;
			if (EditorFiles.changed(base, replaced, animation)) return EditorFiles.CHANGED;
			copyMissing(source, root, from, to);
			to.add(name, animation);
			return null;
		});
	}

	// {} removes the "ucm" entry
	static EditorFiles.Written rows(MinecraftServer server, String pack, EditorFiles.Edit edit) {
		String name = edit.name();
		return change(server, pack, edit.id(), EditorFiles.ANIMATIONS, null, (file, source, root) -> {
			JsonObject rows = JsonParser.parseString(edit.json()).getAsJsonObject();
			if (!(source.get("animations") instanceof JsonObject from) || !(root.get("animations") instanceof JsonObject to)
				|| !from.has(name) && !to.has(name)) return "ucm.editor.bad_rows";
			copyMissing(source, root, from, to);
			JsonObject entries = root.has("ucm") ? root.get("ucm").getAsJsonObject() : new JsonObject();
			if (EditorFiles.changed(edit.base(), entries.has(name) ? entries.get(name) : new JsonObject(), rows)) return EditorFiles.CHANGED;
			if (rows.isEmpty()) entries.remove(name);
			else entries.add(name, rows);
			if (entries.isEmpty()) root.remove("ucm");
			else root.add("ucm", entries);
			return null;
		});
	}

	// null when it was the last one
	@Nullable
	static JsonObject without(JsonObject root, String name) {
		JsonObject animations = root.getAsJsonObject("animations");
		animations.remove(name);
		if (animations.isEmpty()) return null;
		if (root.get("ucm") instanceof JsonObject rows) {
			rows.remove(name);
			if (rows.isEmpty()) root.remove("ucm");
		}
		return root;
	}

	private static void copyMissing(JsonObject source, JsonObject root, JsonObject from, JsonObject to) {
		copyEvents(source, root, from.keySet().stream().filter(other -> !to.has(other)).toList());
		for (String other : from.keySet()) {
			if (!to.has(other)) to.add(other, from.get(other));
		}
	}

	private static void copyEvents(JsonObject source, JsonObject root, List<String> names) {
		if (!(source.get("ucm") instanceof JsonObject from) || root.has("ucm") && !root.get("ucm").isJsonObject()) return;
		JsonObject to = root.has("ucm") ? root.getAsJsonObject("ucm") : new JsonObject();
		for (String name : names) {
			if (from.has(name) && !to.has(name)) to.add(name, from.get(name));
		}
		if (!to.isEmpty()) root.add("ucm", to);
	}

	private interface Change {
		@Nullable
		String apply(ResourceLocation file, JsonObject source, JsonObject root);
	}

	private static EditorFiles.Written change(MinecraftServer server, String open, String id, Set<String> folders, @Nullable JsonObject empty, Change change) {
		if (!EditorFiles.isSafe(id, folders)) return new EditorFiles.Written(id, null, empty == null ? "ucm.editor.not_found" : "ucm.editor.bad_id");
		ResourceLocation file = ResourceLocation.parse(id);
		Resource resource = server.getResourceManager().getResource(EditorFiles.FILES.idToFile(file)).orElse(null);
		String packId = EditorFiles.packFor(server, file, resource, open);
		if (packId == null) return new EditorFiles.Written(id, null, "ucm.editor.pack.gone");
		EditorFiles.Written off = EditorFiles.keptOff(server, packId, id);
		if (off != null) return off;
		Path pack = EditorFiles.packDir(server, packId), path = EditorFiles.target(pack, file);
		if (resource == null && empty == null && !Files.exists(path)) return new EditorFiles.Written(id, null, "ucm.editor.not_found");
		try {
			Files.createDirectories(path.getParent());
			if (!EditorFiles.inside(pack, path) || Files.isSymbolicLink(path)) return new EditorFiles.Written(id, null, "ucm.editor.bad_id");
			// the open pack's file can differ from the loaded one (disabled or overridden)
			JsonObject disk = Files.exists(path) ? JsonParser.parseString(Files.readString(path)).getAsJsonObject() : null;
			JsonObject source = resource != null ? JsonParser.parseString(EditorFiles.read(resource)).getAsJsonObject() : empty != null ? empty : disk;
			JsonObject root = disk == null ? source : disk;
			String refused = change.apply(file, source, root);
			if (refused != null) return new EditorFiles.Written(id, null, refused);
			EditorFiles.write(pack, file, EditorFiles.pretty(root));
		} catch (JsonParseException | IllegalStateException e) {
			return new EditorFiles.Written(id, null, "ucm.editor.bad_json");
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't save {} from the UCM editor to {}", id, path, e);
			return new EditorFiles.Written(id, null, "ucm.editor.io_failed");
		}
		return EditorFiles.written(id, packId, resource);
	}

	private AnimationSaves() {
	}
}
