package com.alexander.ucm.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.data.ScriptReloadListener;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.MoveParser;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.WeaponParser;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonWriter;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.level.storage.LevelResource;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.regex.Pattern;

public final class EditorFiles {
	public static final String PACK = "file/ucm";
	public static final int MAX_ID = 256;
	public static final String CHANGED = "ucm.editor.changed_on_disk";
	public static final int MAX_JSON = 262144;
	private static final String FOLDER_PACK = "file/";
	private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().serializeNulls().create();
	private static final FileToIdConverter FILES = FileToIdConverter.json(Constants.MOD_ID);
	private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]+");
	private static final Pattern PATH = Pattern.compile("[a-z0-9_./-]+");
	private static final Set<String> FOLDERS = Set.of("events", "functions", "overrides", "data", "goals", "ai");
	private static final Set<String> NAMING = Set.of("events", "functions", "overrides", "data", "goals", "ai", "moves", "weapons");
	private static final Set<String> ANIMATIONS = Set.of("animations");
	private static final Set<String> MOVES = Set.of("moves");
	private static final Set<String> WEAPONS = Set.of("weapons");
	private static boolean saving;

	public record File(String id, String pack, boolean editable, int errors) {
	}

	public record Source(String id, String json, boolean editable, List<LoadError> errors) {
	}

	public record Result(String id, boolean ok, String message, List<LoadError> errors, List<File> files, List<String> used) {
	}

	public static boolean allowed(ServerPlayer player) {
		return player.hasPermissions(2) || player.server.isSingleplayerOwner(player.getGameProfile());
	}

	public static boolean isScript(ResourceLocation id) {
		return FOLDERS.contains(id.getPath().split("/", 2)[0]);
	}

	public static void reset() {
		saving = false;
	}

	public static List<File> list(MinecraftServer server) {
		List<LoadError> errors = Scripts.current().errors();
		List<File> files = new ArrayList<>();
		Map<String, Boolean> editable = new HashMap<>();
		for (Map.Entry<ResourceLocation, Resource> entry : FILES.listMatchingResources(server.getResourceManager()).entrySet()) {
			ResourceLocation id = FILES.fileToId(entry.getKey());
			if (id.toString().length() > MAX_ID) continue;
			String pack = entry.getValue().sourcePackId();
			int count = (int) errors.stream().filter(error -> error.file().equals(id)).count();
			files.add(new File(id.toString(), pack, editable.computeIfAbsent(pack, key -> editable(server, key)), count));
		}
		files.sort((a, b) -> a.id().compareTo(b.id()));
		return files;
	}

	@Nullable
	public static Source load(MinecraftServer server, String id) {
		ResourceLocation file = ResourceLocation.tryParse(id);
		if (file == null) return null;
		Resource resource = server.getResourceManager().getResource(FILES.idToFile(file)).orElse(null);
		if (resource == null) return null;
		String json;
		try {
			json = read(resource);
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't read UCM file {}", id, e);
			return null;
		}
		return new Source(id, json, editable(server, resource.sourcePackId()), errors(file));
	}

	public static void save(ServerPlayer player, String id, String json, String base, Consumer<Result> reply) {
		if (allowed(player)) save(player.server, id, json, base, reply);
		else reply.accept(denied(id));
	}

	public static void save(MinecraftServer server, String id, String json, String base, Consumer<Result> reply) {
		finish(server, List.of(saveScript(server, id, json, base)), results -> reply.accept(results.getFirst()));
	}

	private static Written saveScript(MinecraftServer server, String id, String json, String base) {
		Path added = path(server, id);
		if (added == null) return new Written(id, null, "ucm.editor.bad_id");
		if (json.getBytes(StandardCharsets.UTF_8).length > MAX_JSON) return new Written(id, null, "ucm.editor.too_large");
		if (!isObject(json)) return new Written(id, null, "ucm.editor.bad_json");
		if (saving) return new Written(id, null, "ucm.editor.busy");
		ResourceLocation file = ResourceLocation.parse(id);
		Resource resource = server.getResourceManager().getResource(FILES.idToFile(file)).orElse(null);
		boolean fresh = base.equals("null");
		if (fresh && (resource != null || Files.exists(added))) return new Written(id, null, "ucm.editor.exists");
		Path pack = packFor(server, resource);
		Path path = target(pack, file);
		try {
			Files.createDirectories(path.getParent());
			if (!inside(pack, path) || Files.isSymbolicLink(path)) return new Written(id, null, "ucm.editor.bad_id");
			String disk = Files.exists(path) ? Files.readString(path) : resource != null ? read(resource) : null;
			if (!fresh && disk == null && !base.isEmpty()) return new Written(id, null, "ucm.editor.not_found");
			if (!fresh && disk != null && changed(base, disk, json)) return new Written(id, null, CHANGED);
			write(pack, path, json);
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't save {} from the UCM editor to {}", id, path, e);
			return new Written(id, null, "ucm.editor.io_failed");
		}
		return written(server, id, resource);
	}

	public record Edit(String id, String name, String json, String base) {
	}

	public static void save(ServerPlayer player, List<Edit> edits, Consumer<List<Result>> reply) {
		if (allowed(player)) save(player.server, edits, reply);
		else reply.accept(edits.stream().map(edit -> denied(edit.id())).toList());
	}

	public static void save(MinecraftServer server, List<Edit> edits, Consumer<List<Result>> reply) {
		List<Written> written = new ArrayList<>();
		String stop = saving ? "ucm.editor.busy" : null;
		Map<ResourceLocation, Move> moves = new HashMap<>(Scripts.current().moves().moves());
		Map<ResourceLocation, JsonElement> files = new HashMap<>(Scripts.current().moves().files());
		for (Edit edit : edits) {
			if (stop != null) {
				written.add(new Written(edit.id(), null, stop));
				continue;
			}
			String path = edit.id().substring(edit.id().indexOf(':') + 1);
			Written file = path.startsWith(Moves.MOVES) ? saveMove(server, edit) : path.startsWith(Moves.WEAPONS) ? saveWeapon(server, edit, edits, moves, files) : saveAnimation(server, edit);
			written.add(file);
			if (file.pack() != null && path.startsWith(Moves.MOVES)) {
				Move move = MoveParser.parse(ResourceLocation.parse(edit.id()), JsonParser.parseString(edit.json()));
				moves.put(move.id(), move);
			}
			if (file.pack() != null && path.startsWith(Moves.WEAPONS)) files.put(ResourceLocation.parse(edit.id()), JsonParser.parseString(edit.json()));
			if (file.pack() == null) stop = "ucm.editor.skipped";
		}
		finish(server, written, reply);
	}

	private static Written saveAnimation(MinecraftServer server, Edit edit) {
		String name = edit.name(), base = edit.base();
		JsonObject empty = new JsonObject();
		empty.addProperty("format_version", "1.8.0");
		empty.add("animations", new JsonObject());
		return change(server, edit.id(), ANIMATIONS, base.equals("null") ? empty : null, (file, source, root) -> {
			JsonElement animation = JsonParser.parseString(edit.json());
			if (!(source.get("animations") instanceof JsonObject from) || !(root.get("animations") instanceof JsonObject to)
				|| !from.has(name) && !to.has(name) && !base.equals("null") || Animations.parse(file, name, animation) == null) return "ucm.editor.bad_animation";
			if (!from.has(name) && !to.has(name) && Scripts.current().animation(Animations.parse(file, name, animation).id()) != null) return "ucm.editor.name_taken";
			JsonElement replaced = to.has(name) ? to.get(name) : from.has(name) ? from.get(name) : JsonNull.INSTANCE;
			if (changed(base, replaced, animation)) return CHANGED;
			for (String other : from.keySet()) {
				if (!to.has(other)) to.add(other, from.get(other));
			}
			to.add(name, animation);
			return null;
		});
	}

	private static Written saveMove(MinecraftServer server, Edit edit) {
		return replace(server, edit, MOVES, (file, json) -> MoveParser.parse(file, json) == null ? "ucm.editor.bad_move" : null);
	}

	private static Written saveWeapon(MinecraftServer server, Edit edit, List<Edit> edits, Map<ResourceLocation, Move> moves, Map<ResourceLocation, JsonElement> files) {
		DynamicOps<JsonElement> ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
		return replace(server, edit, WEAPONS, (file, json) -> {
			if (WeaponParser.parse(file, json, moves, files, ops, new ArrayList<>()) == null) return "ucm.editor.bad_weapon";
			Map<ResourceLocation, JsonElement> after = new HashMap<>(files);
			for (Edit each : edits) {
				ResourceLocation id = ResourceLocation.tryParse(each.id());
				if (id != null && id.getPath().startsWith(Moves.WEAPONS)) after.put(id, JsonParser.parseString(each.json()));
			}
			return WeaponParser.breaks(file, moves, files, after, ops);
		});
	}

	private static Written replace(MinecraftServer server, Edit edit, Set<String> folders, BiFunction<ResourceLocation, JsonObject, String> refused) {
		boolean fresh = edit.base().equals("null");
		return change(server, edit.id(), folders, fresh ? new JsonObject() : null, (file, source, root) -> {
			JsonObject json = JsonParser.parseString(edit.json()).getAsJsonObject();
			String reason = refused.apply(file, json);
			if (reason != null) return reason;
			if (fresh && !root.isEmpty()) return "ucm.editor.exists";
			if (!fresh && changed(edit.base(), root, json)) return CHANGED;
			List.copyOf(root.keySet()).forEach(root::remove);
			json.entrySet().forEach(entry -> root.add(entry.getKey(), entry.getValue()));
			return null;
		});
	}

	private static boolean changed(String base, JsonElement disk, JsonElement saving) {
		return !base.isEmpty() && !JsonParser.parseString(base).equals(disk) && !saving.equals(disk);
	}

	private static boolean changed(String base, String disk, String saving) {
		try {
			return changed(base, JsonParser.parseString(disk), JsonParser.parseString(saving));
		} catch (JsonParseException e) {
			return !base.isEmpty() && !base.equals(disk) && !saving.equals(disk);
		}
	}

	private interface Change {
		@Nullable
		String apply(ResourceLocation file, JsonObject source, JsonObject root);
	}

	private record Written(String id, @Nullable String pack, String message) {
	}

	private static Written change(MinecraftServer server, String id, Set<String> folders, @Nullable JsonObject empty, Change change) {
		Path added = path(server, id, folders);
		ResourceLocation file = ResourceLocation.tryParse(id);
		Resource resource = added != null ? server.getResourceManager().getResource(FILES.idToFile(file)).orElse(null) : null;
		if (resource == null && (added == null || empty == null && !Files.exists(added))) return new Written(id, null, empty == null ? "ucm.editor.not_found" : "ucm.editor.bad_id");
		Path pack = packFor(server, resource);
		Path path = target(pack, file);
		try {
			Files.createDirectories(path.getParent());
			if (!inside(pack, path) || Files.isSymbolicLink(path)) return new Written(id, null, "ucm.editor.bad_id");
			JsonObject disk = Files.exists(path) ? JsonParser.parseString(Files.readString(path)).getAsJsonObject() : null;
			JsonObject source = resource != null ? JsonParser.parseString(read(resource)).getAsJsonObject() : empty != null ? empty : disk;
			JsonObject root = disk == null ? source : disk;
			String refused = change.apply(file, source, root);
			if (refused != null) return new Written(id, null, refused);
			write(pack, path, pretty(root));
		} catch (JsonParseException | IllegalStateException e) {
			return new Written(id, null, "ucm.editor.bad_json");
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't save {} from the UCM editor to {}", id, path, e);
			return new Written(id, null, "ucm.editor.io_failed");
		}
		return written(server, id, resource);
	}

	private static Path packFor(MinecraftServer server, @Nullable Resource resource) {
		Path own = resource == null ? null : folderPack(server, resource.sourcePackId());
		return own == null ? packDir(server) : own;
	}

	private static Path target(Path pack, ResourceLocation file) {
		return pack.resolve("data").resolve(file.getNamespace()).resolve(Constants.MOD_ID).resolve(file.getPath() + ".json").normalize();
	}

	private static void write(Path pack, Path path, String text) throws IOException {
		Path meta = pack.resolve("pack.mcmeta");
		if (!Files.exists(meta)) Files.writeString(meta, packMeta());
		Files.writeString(path, text);
	}

	private static Written written(MinecraftServer server, String id, @Nullable Resource resource) {
		if (resource != null && folderPack(server, resource.sourcePackId()) != null) return new Written(id, resource.sourcePackId(), "ucm.editor.saved");
		return new Written(id, PACK, resource == null ? "ucm.editor.saved" : "ucm.editor.copied");
	}

	private static void finish(MinecraftServer server, List<Written> written, Consumer<List<Result>> reply) {
		if (written.stream().allMatch(file -> file.pack() == null)) {
			reply.accept(results(server, written));
			return;
		}
		boolean full = written.stream().anyMatch(file -> file.pack() != null && !loaded(server, file));
		reload(server, full, () -> reply.accept(results(server, written)), () -> {
			List<File> files = list(server);
			reply.accept(written.stream().map(file -> new Result(file.id(), false, file.pack() == null ? file.message() : "ucm.editor.reload_failed", List.of(), files, List.of())).toList());
		});
	}

	private static boolean loaded(MinecraftServer server, Written file) {
		return server.getResourceManager().getResourceStack(FILES.idToFile(ResourceLocation.parse(file.id()))).stream()
			.anyMatch(resource -> resource.sourcePackId().equals(file.pack()));
	}

	private static List<Result> results(MinecraftServer server, List<Written> written) {
		List<File> files = list(server);
		return written.stream().map(file -> {
			if (file.pack() == null) return new Result(file.id(), false, file.message(), List.of(), files, List.of());
			boolean shadowed = files.stream().anyMatch(listed -> listed.id().equals(file.id()) && !listed.pack().equals(file.pack()));
			return new Result(file.id(), true, shadowed ? "ucm.editor.shadowed" : file.message(), errors(ResourceLocation.parse(file.id())), files, List.of());
		}).toList();
	}

	private static String read(Resource resource) throws IOException {
		try (InputStream in = resource.open()) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static boolean editable(MinecraftServer server, String pack) {
		return pack.equals(PACK) || folderPack(server, pack) != null;
	}

	@Nullable
	private static Path folderPack(MinecraftServer server, String pack) {
		if (!pack.startsWith(FOLDER_PACK)) return null;
		Path path = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(pack.substring(FOLDER_PACK.length()));
		return Files.isDirectory(path) ? path : null;
	}

	public static String pretty(JsonElement element) {
		StringWriter out = new StringWriter();
		JsonWriter writer = new JsonWriter(out);
		writer.setIndent("\t");
		GSON.toJson(element, writer);
		return out.toString();
	}

	public static void delete(ServerPlayer player, String id, Consumer<Result> reply) {
		if (allowed(player)) delete(player.server, id, reply);
		else reply.accept(denied(id));
	}

	public static void delete(MinecraftServer server, String id, Consumer<Result> reply) {
		Path path = path(server, id);
		if (path == null) {
			reply.accept(fail(server, id, "ucm.editor.bad_id"));
			return;
		}
		if (saving) {
			reply.accept(fail(server, id, "ucm.editor.busy"));
			return;
		}
		try {
			if (!Files.exists(path.getParent()) || !inside(packDir(server), path) || !Files.deleteIfExists(path)) {
				reply.accept(fail(server, id, "ucm.editor.not_in_pack"));
				return;
			}
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't delete UCM file {}", path, e);
			reply.accept(fail(server, id, "ucm.editor.io_failed"));
			return;
		}
		boolean full = server.getResourceManager().listPacks().noneMatch(pack -> pack.packId().equals(PACK));
		reload(server, full, () -> reply.accept(new Result(id, true, "ucm.editor.deleted", errors(ResourceLocation.parse(id)), list(server), List.of())),
			() -> reply.accept(fail(server, id, "ucm.editor.reload_failed")));
	}

	public static void rename(ServerPlayer player, String from, String to, Consumer<Result> reply) {
		if (allowed(player)) rename(player.server, from, to, reply);
		else reply.accept(denied(to));
	}

	public static void rename(MinecraftServer server, String from, String to, Consumer<Result> reply) {
		if (path(server, from) == null || path(server, to) == null || !to.startsWith(from.substring(0, from.indexOf('/') + 1))) {
			reply.accept(fail(server, to, "ucm.editor.bad_id"));
			return;
		}
		if (saving) {
			reply.accept(fail(server, to, "ucm.editor.busy"));
			return;
		}
		Resource resource = server.getResourceManager().getResource(FILES.idToFile(ResourceLocation.parse(from))).orElse(null);
		String refused = move(server, resource, from, to);
		if (refused != null) {
			reply.accept(fail(server, to, refused));
			return;
		}
		String packId = resource == null ? PACK : resource.sourcePackId();
		boolean full = server.getResourceManager().listPacks().noneMatch(pack -> pack.packId().equals(packId));
		reload(server, full,
			() -> reply.accept(new Result(to, true, "ucm.editor.renamed", errors(ResourceLocation.parse(to)), list(server), users(server, from, to))),
			() -> reply.accept(fail(server, to, "ucm.editor.reload_failed")));
	}

	@Nullable
	private static String move(MinecraftServer server, @Nullable Resource resource, String from, String to) {
		if (resource != null && !editable(server, resource.sourcePackId())) return "ucm.editor.read_only";
		ResourceLocation file = ResourceLocation.parse(to);
		Path pack = packFor(server, resource);
		Path source = target(pack, ResourceLocation.parse(from)), path = target(pack, file);
		if (!Files.exists(source)) return "ucm.editor.not_found";
		if (server.getResourceManager().getResource(FILES.idToFile(file)).isPresent() || Files.exists(path) || Files.exists(path(server, to))) return "ucm.editor.exists";
		try {
			Files.createDirectories(path.getParent());
			if (!inside(pack, source) || !inside(pack, path) || Files.isSymbolicLink(source)) return "ucm.editor.bad_id";
			Files.move(source, path);
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't rename {} to {}", source, path, e);
			return "ucm.editor.io_failed";
		}
		return null;
	}

	private static List<String> users(MinecraftServer server, String from, String to) {
		ResourceLocation old = ResourceLocation.parse(from);
		String[] path = old.getPath().split("/", 2);
		Set<String> ids = Set.of(from, old.getNamespace() + ":" + path[1]);
		String field = path[0].equals("functions") ? "function" : path[0].equals("data") ? "key" : null;
		List<String> users = new ArrayList<>();
		parsed(server, NAMING).forEach((file, json) -> {
			String id = file.toString();
			if (id.equals(to) || id.length() > MAX_ID) return;
			String local = file.getNamespace().equals(old.getNamespace()) ? field : null;
			if (mentions(json, ids, local, new JsonPrimitive(path[1]))) users.add(id);
		});
		users.sort(null);
		return users;
	}

	private static boolean mentions(JsonElement json, Set<String> ids, @Nullable String field, JsonPrimitive bare) {
		if (json instanceof JsonObject object) return object.entrySet().stream()
			.anyMatch(entry -> ids.contains(entry.getKey()) || entry.getKey().equals(field) && entry.getValue().equals(bare) || mentions(entry.getValue(), ids, field, bare));
		if (json instanceof JsonArray array) return array.asList().stream().anyMatch(value -> mentions(value, ids, field, bare));
		return json instanceof JsonPrimitive value && value.isString() && ids.contains(value.getAsString());
	}

	private static Map<ResourceLocation, JsonElement> parsed(MinecraftServer server, Set<String> folders) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		FILES.listMatchingResources(server.getResourceManager()).forEach((location, resource) -> {
			ResourceLocation file = FILES.fileToId(location);
			if (!folders.contains(file.getPath().split("/", 2)[0])) return;
			try {
				files.put(file, JsonParser.parseString(read(resource)));
			} catch (IOException | JsonParseException e) {
				Constants.LOGGER.debug("Skipped {}, it doesn't parse", file, e);
			}
		});
		return files;
	}

	public static List<LoadError> check(MinecraftServer server, String id, String json) {
		ResourceLocation file = ResourceLocation.tryParse(id);
		if (file == null || path(server, id) == null) return List.of();
		Map<ResourceLocation, JsonElement> files = parsed(server, FOLDERS);
		try {
			files.put(file, JsonParser.parseString(json));
		} catch (JsonParseException e) {
			return List.of();
		}
		return Scripts.load(files, Side.SERVER, server.registryAccess()).errors().stream().filter(error -> error.file().equals(file)).toList();
	}

	@Nullable
	public static Path path(MinecraftServer server, String id) {
		return path(server, id, FOLDERS);
	}

	@Nullable
	private static Path path(MinecraftServer server, String id, Set<String> folders) {
		int colon = id.indexOf(':');
		if (colon < 0 || id.length() > MAX_ID) return null;
		String namespace = id.substring(0, colon), path = id.substring(colon + 1);
		if (!NAMESPACE.matcher(namespace).matches() || !PATH.matcher(path).matches()) return null;
		String[] segments = path.split("/", -1);
		if (segments.length < 2 || !folders.contains(segments[0])) return null;
		for (String segment : segments) {
			if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) return null;
		}
		Path data = packDir(server).resolve("data").toAbsolutePath().normalize();
		Path file = data.resolve(namespace).resolve(Constants.MOD_ID).resolve(path + ".json").normalize();
		return file.startsWith(data) ? file : null;
	}

	private static boolean inside(Path pack, Path path) throws IOException {
		return path.getParent().toRealPath().startsWith(pack.toRealPath());
	}

	private static Path packDir(MinecraftServer server) {
		return server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(Constants.MOD_ID);
	}

	private static String packMeta() {
		int format = SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA);
		return "{\n\t\"pack\": {\n\t\t\"pack_format\": " + format + ",\n\t\t\"description\": \"UCM scripts made in the editor\"\n\t}\n}\n";
	}

	private static void reload(MinecraftServer server, boolean full, Runnable done, Runnable failed) {
		if (!full) {
			ScriptReloadListener.reload(server);
			done.run();
			return;
		}
		PackRepository packs = server.getPackRepository();
		packs.reload();
		List<String> selected = new ArrayList<>(packs.getSelectedIds());
		if (!selected.contains(PACK) && Files.isDirectory(packDir(server))) selected.add(PACK);
		saving = true;
		server.reloadResources(selected).whenComplete((ok, error) -> {
			saving = false;
			if (error == null) {
				done.run();
				return;
			}
			Constants.LOGGER.warn("UCM editor reload failed", error);
			failed.run();
		});
	}

	private static List<LoadError> errors(ResourceLocation file) {
		return Scripts.current().errors().stream().filter(error -> error.file().equals(file)).toList();
	}

	private static boolean isObject(String json) {
		try {
			return JsonParser.parseString(json).isJsonObject();
		} catch (JsonParseException e) {
			return false;
		}
	}

	public static Result fail(MinecraftServer server, String id, String message) {
		return new Result(id, false, message, List.of(), list(server), List.of());
	}

	private static Result denied(String id) {
		return new Result(id, false, "ucm.editor.no_permission", List.of(), List.of(), List.of());
	}

	private EditorFiles() {
	}
}
