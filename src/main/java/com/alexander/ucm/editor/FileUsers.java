package com.alexander.ucm.editor;

import com.alexander.ucm.state.StateFile;
import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.CustomQuery;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.particle.ParticleFile;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.Parser;
import com.alexander.ucm.store.DataTypes;
import com.alexander.ucm.store.Table;
import com.google.common.collect.Sets;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.MinecraftServer;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class FileUsers {
	private static final ResourceLocation CUSTOM_PARTICLE = Constants.id("custom_particle");

	static List<String> of(MinecraftServer server, String from, String to) {
		ResourceLocation old = ResourceLocation.parse(from);
		if (TagFiles.isTag(old.getPath())) return tagUsers(server, old);
		if (DamageFiles.isDamageType(old.getPath())) return damageUsers(server, old, to);
		if (old.getPath().startsWith(DataTypes.TYPES)) return typeUsers(server, old, to);
		if (old.getPath().startsWith(CustomQuery.QUERIES)) return queryUsers(server, old);
		if (old.getPath().startsWith(ParticleFile.PARTICLES)) return particleUsers(server, old, to);
		if (old.getPath().startsWith(EffectFile.EFFECTS)) return effectUsers(server, old, to);
		if (old.getPath().startsWith(StateFile.STATES)) return stateUsers(server, old, to);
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
			case "weapons" -> "parent";
			default -> null;
		};
		IdKind kind = switch (path[0]) {
			case "data" -> IdKind.DATA_KEY;
			case "keys" -> IdKind.KEY;
			default -> null;
		};
		boolean attack = path[0].equals("attacks"), weapon = path[0].equals("weapons");
		JsonPrimitive bare = new JsonPrimitive(path[1]);
		List<String> users = new ArrayList<>();
		// stop rows in animations name keys too
		Set<String> folders = kind == IdKind.KEY ? Sets.union(EditorFiles.FOLDERS, EditorFiles.ANIMATIONS) : EditorFiles.FOLDERS;
		EditorFiles.parsed(server, folders).forEach((file, json) -> {
			String id = file.toString();
			if (id.equals(to) || id.length() > EditorFiles.MAX_ID) return;
			// bare attack and weapon names mean ucm:, others mean the file's own namespace
			boolean local = old.getNamespace().equals(attack || weapon ? Constants.MOD_ID : file.getNamespace());
			if (mentions(json, ids, local ? field : null, kind, bare) || attack && local && follows(file, json, bare)) users.add(id);
		});
		users.sort(null);
		return users;
	}

	// name "" means every animation in the file
	static List<String> animation(MinecraftServer server, ResourceLocation file, String name) {
		Map<ResourceLocation, JsonElement> files = EditorFiles.parsed(server, Sets.union(EditorFiles.FOLDERS, EditorFiles.ANIMATIONS));
		if (!(files.get(file) instanceof JsonObject own) || !(own.get("animations") instanceof JsonObject animations)) return List.of();
		Set<String> names = name.isEmpty() ? Set.copyOf(animations.keySet()) : Set.of(name);
		Set<String> paths = names.stream().map(Animations::path).collect(Collectors.toSet());
		Set<String> ids = paths.stream().map(path -> file.getNamespace() + ":" + path).collect(Collectors.toSet());
		// its own rows don't count
		names.forEach(gone -> {
			animations.remove(gone);
			if (own.get("ucm") instanceof JsonObject rows) rows.remove(gone);
		});
		// scripts can leave out ucm:
		String field = file.getNamespace().equals(Constants.MOD_ID) ? "animation" : null;
		return files.entrySet().stream()
			.filter(entry -> mentions(entry.getValue(), ids, null, null, JsonNull.INSTANCE)
				|| paths.stream().anyMatch(path -> mentions(entry.getValue(), Set.of(), field, null, new JsonPrimitive(path))))
			.map(entry -> entry.getKey().toString()).filter(id -> id.length() <= EditorFiles.MAX_ID).sorted().toList();
	}

	// goals the New dialog made for these animations, in the same pack and never changed
	static List<ResourceLocation> starterGoals(MinecraftServer server, ResourceLocation file, String name) {
		List<Resource> copies = EditorFiles.stack(server, file);
		if (copies.isEmpty() || !(EditorFiles.parse(file, copies.getLast()) instanceof JsonObject own)
			|| !(own.get("animations") instanceof JsonObject animations)) return List.of();
		List<ResourceLocation> goals = new ArrayList<>();
		for (String each : name.isEmpty() ? animations.keySet() : Set.of(name)) {
			ResourceLocation animation = file.withPath(Animations.path(each));
			ResourceLocation goal = animation.withPrefix("goals/");
			List<Resource> stack = EditorFiles.stack(server, goal);
			if (stack.isEmpty() || !stack.getLast().sourcePackId().equals(copies.getLast().sourcePackId())) continue;
			if (!(EditorFiles.parse(goal, stack.getLast()) instanceof JsonObject json) || !(json.get("entities") instanceof JsonPrimitive entities)) continue;
			ResourceLocation mob = ResourceLocation.tryParse(entities.getAsString());
			if (mob != null && file.getPath().equals("animations/" + mob.getPath())
				&& Starters.untouched(json.toString(), entities.getAsString(), animation)) goals.add(goal);
		}
		return goals;
	}

	// the game drops a whole tag when a required entry is missing
	static List<String> requiring(MinecraftServer server, ResourceLocation type) {
		ResourceLocation id = type.withPath(type.getPath().substring(DamageFiles.TYPES.length()));
		return EditorFiles.tags(server).stream()
			.filter(tag -> tag.getPath().startsWith(TagFiles.DAMAGE_TYPES))
			.filter(tag -> EditorFiles.stack(server, tag).stream().anyMatch(copy -> requires(EditorFiles.parse(tag, copy), id)))
			.map(ResourceLocation::toString).sorted().toList();
	}

	private static boolean requires(@Nullable JsonElement json, ResourceLocation id) {
		if (!(json instanceof JsonObject tag) || !(tag.get("values") instanceof JsonArray values)) return false;
		return values.asList().stream().anyMatch(value -> {
			if (value instanceof JsonObject entry) {
				if (entry.get("required") instanceof JsonPrimitive p && !p.getAsBoolean()) return false;
				value = entry.get("id");
			}
			return value instanceof JsonPrimitive p && id.equals(ResourceLocation.tryParse(p.getAsString()));
		});
	}

	private static List<String> tagUsers(MinecraftServer server, ResourceLocation old) {
		String folder = TagFiles.folder(old.getPath());
		Set<String> ids = Set.of("#" + old.getNamespace() + ":" + old.getPath().substring(folder.length()));
		List<String> users = new ArrayList<>();
		EditorFiles.parsed(server, EditorFiles.FOLDERS).forEach((file, json) -> {
			if (file.toString().length() <= EditorFiles.MAX_ID && mentions(json, ids, null, null, JsonNull.INSTANCE)) users.add(file.toString());
		});
		users.addAll(tagsWith(server, folder, ids));
		users.sort(null);
		return users;
	}

	private static List<String> tagsWith(MinecraftServer server, String folder, Set<String> ids) {
		return EditorFiles.tags(server).stream()
			.filter(tag -> tag.getPath().startsWith(folder))
			.filter(tag -> EditorFiles.stack(server, tag).stream().anyMatch(copy -> mentions(EditorFiles.parse(tag, copy), ids, null, null, JsonNull.INSTANCE)))
			.map(ResourceLocation::toString).toList();
	}

	private static List<String> damageUsers(MinecraftServer server, ResourceLocation old, String to) {
		String name = old.getPath().substring(DamageFiles.TYPES.length());
		Set<String> ids = Set.of(old.getNamespace() + ":" + name);
		// scripts can leave out ucm:
		String field = old.getNamespace().equals(Constants.MOD_ID) ? "damage_type" : null;
		List<String> users = new ArrayList<>(tagsWith(server, TagFiles.DAMAGE_TYPES, ids));
		EditorFiles.parsed(server, Sets.union(EditorFiles.FOLDERS, EditorFiles.ANIMATIONS)).forEach((file, json) -> {
			String id = file.toString();
			if (!id.equals(to) && id.length() <= EditorFiles.MAX_ID && mentions(json, ids, field, null, new JsonPrimitive(name))) users.add(id);
		});
		users.sort(null);
		return users;
	}

	private static List<String> typeUsers(MinecraftServer server, ResourceLocation old, String to) {
		ResourceLocation type = old.withPath(old.getPath().substring(DataTypes.TYPES.length()));
		return EditorFiles.parsed(server, Sets.union(EditorFiles.FOLDERS, EditorFiles.ANIMATIONS)).entrySet().stream()
			.filter(entry -> namesType(entry.getKey(), entry.getValue(), type))
			.map(entry -> entry.getKey().toString()).filter(id -> !id.equals(to) && id.length() <= EditorFiles.MAX_ID).sorted().toList();
	}

	private static boolean namesType(ResourceLocation file, @Nullable JsonElement json, ResourceLocation type) {
		if (json instanceof JsonArray array) return array.asList().stream().anyMatch(value -> namesType(file, value, type));
		if (!(json instanceof JsonObject object)) return false;
		return object.entrySet().stream().anyMatch(entry -> switch (entry.getKey()) {
			case "params", "state" -> entry.getValue() instanceof JsonObject declared
				&& declared.asMap().values().stream().anyMatch(name -> isType(file, name, type));
			case "returns", "holds", "data_type" -> isType(file, entry.getValue(), type);
			// everywhere else it's a block's own type
			case "type" -> Stream.of("data/", Table.TABLES, DataTypes.TYPES).anyMatch(file.getPath()::startsWith) && isType(file, entry.getValue(), type);
			default -> false;
		} || namesType(file, entry.getValue(), type));
	}

	private static boolean isType(ResourceLocation file, JsonElement name, ResourceLocation type) {
		return name instanceof JsonPrimitive p && type.equals(ValueType.id(ValueType.base(p.getAsString()), file.getNamespace()));
	}

	private static List<String> queryUsers(MinecraftServer server, ResourceLocation old) {
		ResourceLocation query = old.withPath(old.getPath().substring(CustomQuery.QUERIES.length()));
		return EditorFiles.parsed(server, EditorFiles.ANIMATIONS).entrySet().stream()
			.filter(entry -> Animations.load(Map.of(entry.getKey(), entry.getValue()), new ArrayList<>()).values().stream()
				.anyMatch(animation -> animation.customQueries().contains(query)))
			.map(entry -> entry.getKey().toString()).filter(id -> id.length() <= EditorFiles.MAX_ID).sorted().toList();
	}

	private static List<String> particleUsers(MinecraftServer server, ResourceLocation old, String to) {
		ResourceLocation particle = old.withPath(old.getPath().substring(ParticleFile.PARTICLES.length()));
		return EditorFiles.parsed(server, Sets.union(EditorFiles.FOLDERS, EditorFiles.ANIMATIONS)).entrySet().stream()
			.filter(entry -> spawns(entry.getKey(), entry.getValue(), particle))
			.map(entry -> entry.getKey().toString()).filter(id -> !id.equals(to) && id.length() <= EditorFiles.MAX_ID).sorted().toList();
	}

	private static boolean spawns(ResourceLocation file, @Nullable JsonElement json, ResourceLocation particle) {
		if (json instanceof JsonArray array) return array.asList().stream().anyMatch(value -> spawns(file, value, particle));
		if (!(json instanceof JsonObject object)) return false;
		// trail and on_end have no type, the vanilla particle block has another one. effect layers have their own
		boolean custom = !object.has("type") || file.getPath().startsWith(EffectFile.EFFECTS)
			|| object.get("type") instanceof JsonPrimitive type && CUSTOM_PARTICLE.equals(Parser.id(type.getAsString()));
		if (custom && names(file, object.get("particle"), particle)) return true;
		return object.asMap().values().stream().anyMatch(value -> spawns(file, value, particle));
	}

	private static List<String> effectUsers(MinecraftServer server, ResourceLocation old, String to) {
		ResourceLocation effect = old.withPath(old.getPath().substring(EffectFile.EFFECTS.length()));
		return EditorFiles.parsed(server, Sets.union(EditorFiles.FOLDERS, EditorFiles.ANIMATIONS)).entrySet().stream()
			.filter(entry -> plays(entry.getKey(), entry.getValue(), effect))
			.map(entry -> entry.getKey().toString()).filter(id -> !id.equals(to) && id.length() <= EditorFiles.MAX_ID).sorted().toList();
	}

	private static boolean plays(ResourceLocation file, @Nullable JsonElement json, ResourceLocation effect) {
		if (json instanceof JsonArray array) return array.asList().stream().anyMatch(value -> plays(file, value, effect));
		if (!(json instanceof JsonObject object)) return false;
		if (file.getPath().startsWith(Moves.WEAPONS)) {
			// bare ids mean ucm: here
			ResourceLocation ucm = Constants.id(file.getPath());
			return object.get("drag") instanceof JsonObject drag && (names(ucm, drag.get("effect"), effect) || names(ucm, drag.get("touch"), effect));
		}
		if (file.getPath().startsWith(StateFile.STATES) && names(file, object.get("effects"), effect)) return true;
		if (names(file, object.get("effect"), effect)) {
			// rows in animations have no type, potion blocks have an effect input too
			NodeType.Input input = blockInput(object, "effect");
			if (!object.has("type") || input != null && input.ids() == IdKind.CUSTOM_EFFECT) return true;
		}
		return object.asMap().values().stream().anyMatch(value -> plays(file, value, effect));
	}

	private static List<String> stateUsers(MinecraftServer server, ResourceLocation old, String to) {
		ResourceLocation state = old.withPath(old.getPath().substring(StateFile.STATES.length()));
		return EditorFiles.parsed(server, Sets.union(EditorFiles.FOLDERS, EditorFiles.ANIMATIONS)).entrySet().stream()
			.filter(entry -> uses(entry.getKey(), entry.getValue(), state))
			.map(entry -> entry.getKey().toString()).filter(id -> !id.equals(to) && id.length() <= EditorFiles.MAX_ID).sorted().toList();
	}

	// goals have a "state" too, those are their own variables
	private static boolean uses(ResourceLocation file, @Nullable JsonElement json, ResourceLocation state) {
		if (json instanceof JsonArray array) return array.asList().stream().anyMatch(value -> uses(file, value, state));
		if (!(json instanceof JsonObject object)) return false;
		NodeType.Input input = blockInput(object, "state");
		if ((object.has("replaces_original") || input != null && input.ids() == IdKind.STATE) && names(file, object.get("state"), state)) return true;
		if (keyKind(object) == IdKind.STATE && names(file, object.get("key"), state)) return true;
		return object.asMap().values().stream().anyMatch(value -> uses(file, value, state));
	}

	// a block can pick the name, so look inside it
	private static boolean names(ResourceLocation file, @Nullable JsonElement json, ResourceLocation id) {
		if (json instanceof JsonArray array) return array.asList().stream().anyMatch(value -> names(file, value, id));
		if (json instanceof JsonObject object) return object.asMap().values().stream().anyMatch(value -> names(file, value, id));
		return json instanceof JsonPrimitive p && id.equals(Parser.id(p.getAsString(), file.getNamespace()));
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

	static boolean mentions(@Nullable JsonElement json, Set<String> ids, @Nullable String field, @Nullable IdKind kind, JsonElement bare) {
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
		NodeType.Input input = blockInput(object, "key");
		return input == null ? null : input.ids();
	}

	@Nullable
	private static NodeType.Input blockInput(JsonObject object, String name) {
		if (!(object.get("type") instanceof JsonPrimitive p)) return null;
		ResourceLocation id = Parser.id(p.getAsString());
		NodeType type = id == null ? null : ScriptRegistries.NODE_TYPES.get(id);
		return type == null ? null : type.input(name);
	}

	private FileUsers() {
	}
}
