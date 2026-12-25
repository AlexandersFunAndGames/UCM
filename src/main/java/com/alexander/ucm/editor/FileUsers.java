package com.alexander.ucm.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.compile.Parser;
import com.google.common.collect.Sets;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class FileUsers {
	static List<String> of(MinecraftServer server, String from, String to) {
		ResourceLocation old = ResourceLocation.parse(from);
		if (TagFiles.isTag(old.getPath())) return tagUsers(server, old);
		if (AssetFiles.isAsset(old.getPath())) return assetUsers(server, old);
		String[] path = old.getPath().split("/", 2);
		Set<String> ids = Set.of(from, old.getNamespace() + ":" + path[1]);
		// only these fields can leave out the namespace and folder
		String field = switch (path[0]) {
			case "functions" -> "function";
			case "data" -> "key";
			case "tables" -> "table";
			case "attacks" -> "attack";
			case "keys" -> "key";
			default -> null;
		};
		IdKind kind = switch (path[0]) {
			case "data" -> IdKind.DATA_KEY;
			case "keys" -> IdKind.KEY;
			default -> null;
		};
		boolean attack = path[0].equals("attacks");
		JsonPrimitive bare = new JsonPrimitive(path[1]);
		List<String> users = new ArrayList<>();
		// stop rows in animations name keys too
		Set<String> folders = kind == IdKind.KEY ? Sets.union(EditorFiles.FOLDERS, EditorFiles.ANIMATIONS) : EditorFiles.FOLDERS;
		EditorFiles.parsed(server, folders).forEach((file, json) -> {
			String id = file.toString();
			if (id.equals(to) || id.length() > EditorFiles.MAX_ID) return;
			// a bare attack name means ucm:, others mean the file's own namespace
			boolean local = old.getNamespace().equals(attack ? Constants.MOD_ID : file.getNamespace());
			if (mentions(json, ids, local ? field : null, kind, bare) || attack && local && follows(file, json, bare)) users.add(id);
		});
		users.sort(null);
		return users;
	}

	private static List<String> tagUsers(MinecraftServer server, ResourceLocation old) {
		String folder = old.getPath().startsWith(TagFiles.ITEMS) ? TagFiles.ITEMS : TagFiles.ENTITIES;
		Set<String> ids = Set.of("#" + old.getNamespace() + ":" + old.getPath().substring(folder.length()));
		List<String> users = new ArrayList<>();
		EditorFiles.parsed(server, EditorFiles.FOLDERS).forEach((file, json) -> {
			if (file.toString().length() <= EditorFiles.MAX_ID && mentions(json, ids, null, null, JsonNull.INSTANCE)) users.add(file.toString());
		});
		for (ResourceLocation tag : EditorFiles.tags(server)) {
			if (!tag.getPath().startsWith(folder)) continue;
			if (EditorFiles.stack(server, tag).stream().anyMatch(copy -> mentions(EditorFiles.parse(tag, copy), ids, null, null, JsonNull.INSTANCE))) users.add(tag.toString());
		}
		users.sort(null);
		return users;
	}

	private static List<String> assetUsers(MinecraftServer server, ResourceLocation old) {
		String name = AssetFiles.scriptId(old);
		if (name == null) return List.of();
		return EditorFiles.parsed(server, Sets.union(EditorFiles.FOLDERS, EditorFiles.ANIMATIONS)).entrySet().stream()
			.filter(entry -> mentions(entry.getValue(), Set.of(name), null, null, JsonNull.INSTANCE))
			.map(entry -> entry.getKey().toString()).filter(id -> id.length() <= EditorFiles.MAX_ID).sorted().toList();
	}

	// ai files have an "after" too, but it names an activity
	private static boolean follows(ResourceLocation file, JsonElement json, JsonPrimitive bare) {
		if (!file.getPath().startsWith("attacks/") || !(json instanceof JsonObject object)) return false;
		JsonElement after = object.get("after");
		return bare.equals(after) || after instanceof JsonArray list && list.contains(bare);
	}

	private static boolean mentions(@Nullable JsonElement json, Set<String> ids, @Nullable String field, @Nullable IdKind kind, JsonElement bare) {
		if (json instanceof JsonObject object) return object.entrySet().stream()
			.anyMatch(entry -> ids.contains(entry.getKey()) || entry.getKey().equals(field) && entry.getValue().equals(bare) && (kind == null || kind == keyKind(object))
				|| mentions(entry.getValue(), ids, field, kind, bare));
		if (json instanceof JsonArray array) return array.asList().stream().anyMatch(value -> mentions(value, ids, field, kind, bare));
		return json instanceof JsonPrimitive value && value.isString() && ids.contains(value.getAsString());
	}

	@Nullable
	private static IdKind keyKind(JsonObject object) {
		if (object.get("trigger") instanceof JsonPrimitive p) {
			ResourceLocation id = Parser.id(p.getAsString());
			Trigger trigger = id == null ? null : Triggers.REGISTRY.get(id);
			return trigger == null ? null : trigger.key();
		}
		if (!(object.get("type") instanceof JsonPrimitive p)) return null;
		ResourceLocation id = Parser.id(p.getAsString());
		NodeType type = id == null ? null : ScriptRegistries.NODE_TYPES.get(id);
		NodeType.Input input = type == null ? null : type.input("key");
		return input == null ? null : input.ids();
	}

	private FileUsers() {
	}
}
