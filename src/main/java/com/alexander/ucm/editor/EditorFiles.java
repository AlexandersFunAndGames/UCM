package com.alexander.ucm.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.data.ScriptReloadListener;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.script.ScriptFunction;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.store.Table;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonWriter;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.WorldDataConfiguration;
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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public final class EditorFiles {
	public static final String PACK = "file/ucm";
	public static final int MAX_ID = 256;
	public static final String CHANGED = "ucm.editor.changed_on_disk";
	public static final int MAX_JSON = 262144;
	public static final String FOLDER_PACK = "file/";
	private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().serializeNulls().create();
	private static final FileToIdConverter FILES = FileToIdConverter.json(Constants.MOD_ID);
	private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]+");
	private static final Pattern PATH = Pattern.compile("[a-z0-9_./-]+");
	static final Set<String> FOLDERS = Set.of("events", "functions", "overrides", "data", "tables", "goals", "ai", "attacks", "keys", "tags",
		"textures", "sounds", "lang");
	static final Set<String> ANIMATIONS = Set.of("animations");
	static boolean saving;

	public record File(String id, String pack, boolean editable, int errors, long changed, Map<String, String> params, Map<String, Long> packs) {
		// copies of these files add up, only the open pack's copy is editable
		public File in(String open) {
			if (packs.isEmpty()) return this;
			boolean ours = packs.containsKey(open);
			return new File(id, ours ? open : pack, ours, errors, ours ? packs.get(open) : changed, params, packs);
		}
	}

	public record Source(String id, String json, boolean editable, List<LoadError> errors, String others) {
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
		EditorPacks.importing = false;
	}

	public static List<File> list(MinecraftServer server) {
		List<LoadError> errors = Scripts.current().errors();
		List<File> files = new ArrayList<>();
		Map<String, Boolean> editable = new HashMap<>();
		for (Map.Entry<ResourceLocation, Resource> entry : FILES.listMatchingResources(server.getResourceManager()).entrySet()) {
			ResourceLocation id = FILES.fileToId(entry.getKey());
			String path = id.getPath();
			if (id.toString().length() > MAX_ID || path.startsWith("moves/") || TagFiles.isTag(path) || AssetFiles.isAsset(path)) continue;
			String pack = entry.getValue().sourcePackId();
			int count = (int) errors.stream().filter(error -> error.file().equals(id)).count();
			Map<String, Long> packs = new LinkedHashMap<>();
			if (id.getPath().startsWith(Table.TABLES)) {
				server.getResourceManager().getResourceStack(entry.getKey())
					.forEach(copy -> packs.put(copy.sourcePackId(), lastChanged(server, copy.sourcePackId(), id)));
			}
			files.add(new File(id.toString(), pack, editable.computeIfAbsent(pack, key -> editable(server, key)), count, lastChanged(server, pack, id), params(id), packs));
		}
		for (ResourceLocation id : tags(server)) {
			LinkedHashMap<String, Long> packs = new LinkedHashMap<>();
			server.getResourceManager().getResourceStack(location(id))
				.forEach(copy -> packs.put(copy.sourcePackId(), lastChanged(server, copy.sourcePackId(), id)));
			String pack = packs.lastEntry().getKey();
			files.add(new File(id.toString(), pack, editable.computeIfAbsent(pack, key -> editable(server, key)), 0, packs.get(pack), Map.of(), packs));
		}
		for (ResourceLocation id : assets(server)) {
			List<Resource> stack = stack(server, id);
			String pack = stack.getLast().sourcePackId();
			Map<String, Long> packs = new LinkedHashMap<>();
			if (addsUp(id)) stack.forEach(copy -> packs.put(copy.sourcePackId(), lastChanged(server, copy.sourcePackId(), id)));
			files.add(new File(id.toString(), pack, editable.computeIfAbsent(pack, key -> editable(server, key)), 0, lastChanged(server, pack, id), Map.of(), packs));
		}
		files.sort((a, b) -> a.id().compareTo(b.id()));
		return files;
	}

	static Set<ResourceLocation> tags(MinecraftServer server) {
		Set<ResourceLocation> tags = new HashSet<>();
		for (String folder : List.of(TagFiles.ENTITIES, TagFiles.ITEMS)) {
			for (ResourceLocation location : inPacks(server, PackType.SERVER_DATA, folder.substring(0, folder.length() - 1))) {
				if (!location.getPath().endsWith(".json")) continue;
				ResourceLocation id = location.withPath(path -> path.substring(0, path.length() - ".json".length()));
				if (id.toString().length() <= MAX_ID) tags.add(id);
			}
		}
		return tags;
	}

	private static Set<ResourceLocation> assets(MinecraftServer server) {
		Set<ResourceLocation> assets = new HashSet<>();
		for (String folder : AssetFiles.FOLDERS) {
			for (ResourceLocation location : inPacks(server, PackType.CLIENT_RESOURCES, folder)) {
				ResourceLocation id = folder.equals("lang") ? location.withPath(path -> path.replaceFirst("\\.json$", "")) : location;
				if (location(id).equals(location) && isSafe(id.toString(), AssetFiles.FOLDERS)) assets.add(id);
			}
		}
		return assets;
	}

	private static Set<ResourceLocation> inPacks(MinecraftServer server, PackType type, String folder) {
		Set<ResourceLocation> found = new HashSet<>();
		folderPacks(server).forEach(pack -> {
			for (String namespace : pack.getNamespaces(type)) pack.listResources(type, namespace, folder, (location, stream) -> found.add(location));
		});
		return found;
	}

	private static Stream<PackResources> folderPacks(MinecraftServer server) {
		return server.getResourceManager().listPacks().filter(pack -> pack.packId().startsWith(FOLDER_PACK));
	}

	public static boolean addsUp(ResourceLocation file) {
		return file.getPath().startsWith(Table.TABLES) || TagFiles.isTag(file.getPath()) || AssetFiles.isLang(file.getPath());
	}

	private static long lastChanged(MinecraftServer server, String pack, ResourceLocation file) {
		return editable(server, pack) ? target(packDir(server, pack), file).toFile().lastModified() : 0;
	}

	private static Map<String, String> params(ResourceLocation file) {
		if (file.getPath().startsWith(Table.TABLES)) {
			Table table = Scripts.current().tables().get(file.withPath(file.getPath().substring(Table.TABLES.length())));
			return table == null ? Map.of() : Map.of("keys", table.keys().toString(), "type", table.type().toString());
		}
		if (!file.getPath().startsWith("functions/")) return Map.of();
		ScriptFunction function = Scripts.current().function(file.withPath(file.getPath().substring("functions/".length())));
		if (function == null) return Map.of();
		Map<String, String> params = new LinkedHashMap<>();
		function.params().forEach((name, type) -> params.put(name, type.toString()));
		return params;
	}

	static List<String> shared(MinecraftServer server, String pack) {
		List<String> shared = new ArrayList<>();
		FILES.listMatchingResourceStacks(server.getResourceManager()).forEach((location, stack) -> {
			if (FILES.fileToId(location).getPath().startsWith(Table.TABLES)) return;
			List<String> packs = stack.stream().map(Resource::sourcePackId).distinct().toList();
			if (packs.size() > 1 && packs.contains(pack)) shared.add(FILES.fileToId(location).toString());
		});
		for (ResourceLocation asset : assets(server)) {
			List<String> packs = stack(server, asset).stream().map(Resource::sourcePackId).toList();
			if (!addsUp(asset) && packs.size() > 1 && packs.contains(pack)) shared.add(asset.toString());
		}
		shared.sort(null);
		return shared;
	}

	@Nullable
	public static Source load(MinecraftServer server, String open, String id) {
		ResourceLocation file = ResourceLocation.tryParse(id);
		if (file == null || AssetFiles.isBinary(file.getPath())) return null;
		Resource resource = edited(server, open, file);
		if (resource == null) return null;
		String json;
		try {
			json = read(resource);
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't read UCM file {}", id, e);
			return null;
		}
		String pack = resource.sourcePackId();
		boolean ours = !addsUp(file) || pack.equals(open);
		boolean checked = TagFiles.isTag(file.getPath()) || AssetFiles.isLang(file.getPath());
		List<LoadError> errors = checked ? check(server, open, id, json) : errors(file);
		return new Source(id, json, ours && editable(server, pack), errors, others(server, file, pack));
	}

	@Nullable
	private static Resource edited(MinecraftServer server, String open, ResourceLocation file) {
		List<Resource> stack = stack(server, file);
		if (stack.isEmpty()) return null;
		if (!addsUp(file)) return stack.getLast();
		return stack.stream().filter(resource -> resource.sourcePackId().equals(open)).findFirst().orElse(stack.getLast());
	}

	static List<Resource> stack(MinecraftServer server, ResourceLocation file) {
		if (AssetFiles.isAsset(file.getPath())) return assetStack(server, location(file));
		List<Resource> stack = server.getResourceManager().getResourceStack(location(file));
		return TagFiles.isTag(file.getPath()) ? stack.stream().filter(resource -> resource.sourcePackId().startsWith(FOLDER_PACK)).toList() : stack;
	}

	// the server's ResourceManager only reads data, not assets
	private static List<Resource> assetStack(MinecraftServer server, ResourceLocation location) {
		List<Resource> stack = new ArrayList<>();
		folderPacks(server).forEach(pack -> {
			IoSupplier<InputStream> file = pack.getResource(PackType.CLIENT_RESOURCES, location);
			if (file != null) stack.add(new Resource(pack, file));
		});
		return stack;
	}

	private static String others(MinecraftServer server, ResourceLocation file, String pack) {
		if (!file.getPath().startsWith(Table.TABLES)) return "";
		JsonObject others = new JsonObject(), entries = new JsonObject();
		Table table = Scripts.current().tables().get(file.withPath(file.getPath().substring(Table.TABLES.length())));
		for (Resource resource : server.getResourceManager().getResourceStack(FILES.idToFile(file))) {
			if (table == null || !table.packs().contains(resource.sourcePackId())) continue;
			if (!(parse(file, resource) instanceof JsonObject copy)) continue;
			if (copy.get("replace") instanceof JsonPrimitive p && p.getAsBoolean()) entries.asMap().clear();
			if (resource.sourcePackId().equals(pack)) continue;
			if (copy.has("default")) others.add("default", copy.get("default"));
			if (copy.get("entries") instanceof JsonObject added) entries.asMap().putAll(added.asMap());
		}
		others.add("entries", entries);
		if (others.toString().length() > MAX_JSON) others.addProperty("entries", entries.size());
		return others.toString();
	}

	public static void add(ServerPlayer player, String pack, String id, Consumer<Result> reply) {
		if (allowed(player)) add(player.server, pack, id, reply);
		else reply.accept(denied(id));
	}

	public static void add(MinecraftServer server, String pack, String id, Consumer<Result> reply) {
		finish(server, List.of(addTable(server, pack, id)), results -> reply.accept(results.getFirst()));
	}

	private static Written addTable(MinecraftServer server, String open, String id) {
		if (!isSafe(id, Set.of("tables"))) return new Written(id, null, "ucm.editor.bad_id");
		if (saving) return new Written(id, null, "ucm.editor.busy");
		ResourceLocation file = ResourceLocation.parse(id);
		if (server.getResourceManager().getResource(FILES.idToFile(file)).isEmpty()) return new Written(id, null, "ucm.editor.not_found");
		if (!open.equals(PACK) && !EditorPacks.exists(server, open)) return new Written(id, null, "ucm.editor.pack.gone");
		Path pack = packDir(server, open), path = target(pack, file);
		try {
			Files.createDirectories(path.getParent());
			if (!inside(pack, path) || Files.isSymbolicLink(path)) return new Written(id, null, "ucm.editor.bad_id");
			// a disabled pack can have the file already, the reload enables it
			if (!Files.exists(path)) write(pack, file, "{\n\t\"entries\": {}\n}");
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't add {} to {}", id, path, e);
			return new Written(id, null, "ucm.editor.io_failed");
		}
		return new Written(id, open, "ucm.editor.tables.added");
	}

	public static void save(ServerPlayer player, String pack, String id, String json, String base, Consumer<Result> reply) {
		if (allowed(player)) save(player.server, pack, id, json, base, reply);
		else reply.accept(denied(id));
	}

	public static void save(MinecraftServer server, String pack, String id, String json, String base, Consumer<Result> reply) {
		finish(server, List.of(saveScript(server, pack, id, json, base)), results -> reply.accept(results.getFirst()));
	}

	// written as typed to keep formatting, base "null" means a new file
	private static Written saveScript(MinecraftServer server, String open, String id, String json, String base) {
		if (!isSafe(id, FOLDERS)) return new Written(id, null, "ucm.editor.bad_id");
		if (json.getBytes(StandardCharsets.UTF_8).length > MAX_JSON) return new Written(id, null, "ucm.editor.too_large");
		if (!isObject(json)) return new Written(id, null, "ucm.editor.bad_json");
		if (saving) return new Written(id, null, "ucm.editor.busy");
		ResourceLocation file = ResourceLocation.parse(id);
		if (AssetFiles.isBinary(file.getPath())) return new Written(id, null, "ucm.editor.bad_id");
		boolean fresh = base.equals("null"), tag = TagFiles.isTag(file.getPath()), lang = AssetFiles.isLang(file.getPath());
		List<LoadError> refused = tag ? TagFiles.check(file, JsonParser.parseString(json))
			: lang ? AssetFiles.checkLang(file, JsonParser.parseString(json)) : List.of();
		if (!refused.isEmpty()) return new Written(id, null, tag ? "ucm.editor.bad_tag" : "ucm.editor.asset.bad_lang", refused);
		// a new tag or lang file adds to what other packs have
		Resource resource = fresh && (tag || lang) ? null : edited(server, open, file);
		String packId = packFor(server, file, resource, open);
		if (packId == null) return new Written(id, null, "ucm.editor.pack.gone");
		Path pack = packDir(server, packId), path = target(pack, file);
		if (fresh && (resource != null || Files.exists(path))) return new Written(id, null, "ucm.editor.exists");
		try {
			Files.createDirectories(path.getParent());
			if (!inside(pack, path) || Files.isSymbolicLink(path)) return new Written(id, null, "ucm.editor.bad_id");
			String disk = Files.exists(path) ? Files.readString(path) : resource != null ? read(resource) : null;
			if (!fresh && disk == null && !base.isEmpty()) return new Written(id, null, "ucm.editor.not_found");
			if (!fresh && disk != null && changed(base, disk, json)) return new Written(id, null, CHANGED);
			write(pack, file, json);
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't save {} from the UCM editor to {}", id, path, e);
			return new Written(id, null, "ucm.editor.io_failed");
		}
		return written(id, packId, resource);
	}

	public static void upload(ServerPlayer player, String pack, String id, byte[] bytes, String subtitle, String event, Consumer<Result> reply) {
		if (allowed(player)) upload(player.server, pack, id, bytes, subtitle, event, reply);
		else reply.accept(denied(id));
	}

	public static void upload(MinecraftServer server, String pack, String id, byte[] bytes, String subtitle, String event, Consumer<Result> reply) {
		finish(server, List.of(saveUpload(server, pack, id, bytes, subtitle, event)), results -> reply.accept(results.getFirst()));
	}

	private static Written saveUpload(MinecraftServer server, String open, String id, byte[] bytes, String subtitle, String event) {
		if (!isSafe(id, AssetFiles.FOLDERS)) return new Written(id, null, "ucm.editor.bad_id");
		ResourceLocation file = ResourceLocation.parse(id);
		if (!open.equals(PACK) && !EditorPacks.exists(server, open)) return new Written(id, null, "ucm.editor.pack.gone");
		if (Files.exists(target(packDir(server, open), file)) || !stack(server, file).isEmpty()) return new Written(id, null, "ucm.editor.exists");
		return saveBytes(server, open, file, bytes, subtitle, event, null);
	}

	public static void copy(ServerPlayer player, String pack, String from, String to, Consumer<Result> reply) {
		if (allowed(player)) copy(player.server, pack, from, to, reply);
		else reply.accept(denied(to));
	}

	public static void copy(MinecraftServer server, String pack, String from, String to, Consumer<Result> reply) {
		finish(server, List.of(copyAsset(server, pack, from, to)), results -> reply.accept(results.getFirst()));
	}

	private static Written copyAsset(MinecraftServer server, String open, String from, String to) {
		if (!isSafe(from, AssetFiles.FOLDERS) || !isSafe(to, AssetFiles.FOLDERS)) return new Written(to, null, "ucm.editor.bad_id");
		if (!open.equals(PACK) && !EditorPacks.exists(server, open)) return new Written(to, null, "ucm.editor.pack.gone");
		ResourceLocation file = ResourceLocation.parse(to);
		Resource source = edited(server, open, ResourceLocation.parse(from));
		if (source == null) return new Written(to, null, "ucm.editor.not_found");
		if (Files.exists(target(packDir(server, open), file)) || !from.equals(to) && !stack(server, file).isEmpty()) return new Written(to, null, "ucm.editor.exists");
		byte[] bytes;
		try (InputStream in = source.open()) {
			bytes = in.readNBytes(AssetFiles.MAX_OGG + 1);
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't read {} to copy it", from, e);
			return new Written(to, null, "ucm.editor.asset.unreadable");
		}
		return saveBytes(server, open, file, bytes, "", "", source);
	}

	private static Written saveBytes(MinecraftServer server, String open, ResourceLocation file, byte[] bytes, String subtitle, String event,
		@Nullable Resource source) {
		String id = file.toString(), refused = AssetFiles.refused(file.getPath(), bytes);
		if (refused != null) return new Written(id, null, refused);
		if (saving) return new Written(id, null, "ucm.editor.busy");
		Path pack = packDir(server, open), path = target(pack, file);
		try {
			SoundEvents sounds = new SoundEvents(pack);
			sounds.added(file, subtitle, event);
			Files.createDirectories(path.getParent());
			if (!inside(pack, path) || Files.isSymbolicLink(path)) return new Written(id, null, "ucm.editor.bad_id");
			makeMeta(pack, file);
			AssetFiles.write(path, bytes, sounds);
		} catch (SoundEvents.Refused e) {
			return new Written(id, null, e.getMessage());
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't save {} from the UCM editor to {}", id, path, e);
			return new Written(id, null, "ucm.editor.io_failed");
		}
		return written(id, open, source);
	}

	public static void changeSound(ServerPlayer player, String pack, String id, String event, String subtitle, List<String> names,
		Consumer<Result> reply) {
		if (allowed(player)) {
			finish(player.server, List.of(saveSound(player.server, pack, id, event, subtitle, names)), results -> reply.accept(results.getFirst()));
		} else {
			reply.accept(denied(id));
		}
	}

	private static Written saveSound(MinecraftServer server, String open, String id, String event, String subtitle, List<String> names) {
		if (!isSafe(id, AssetFiles.FOLDERS) || !id.contains(":sounds/")) return new Written(id, null, "ucm.editor.bad_id");
		if (!open.equals(PACK) && !EditorPacks.exists(server, open)) return new Written(id, null, "ucm.editor.pack.gone");
		if (saving) return new Written(id, null, "ucm.editor.busy");
		ResourceLocation file = ResourceLocation.parse(id);
		Path pack = packDir(server, open);
		try {
			SoundEvents sounds = new SoundEvents(pack);
			sounds.changed(file, event, subtitle, names);
			makeMeta(pack, file);
			sounds.save();
		} catch (SoundEvents.Refused e) {
			return new Written(id, null, e.getMessage());
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't change the sound event {} of {}", event, id, e);
			return new Written(id, null, "ucm.editor.io_failed");
		}
		return new Written(id, open, "ucm.editor.saved");
	}

	public record Edit(String id, String name, String json, String base, boolean rows) {
		public Edit(String id, String name, String json, String base) {
			this(id, name, json, base, false);
		}
	}

	public static void save(ServerPlayer player, String pack, List<Edit> edits, Consumer<List<Result>> reply) {
		if (allowed(player)) save(player.server, pack, edits, reply);
		else reply.accept(edits.stream().map(edit -> denied(edit.id())).toList());
	}

	public static void save(MinecraftServer server, String pack, List<Edit> edits, Consumer<List<Result>> reply) {
		List<Written> written = new ArrayList<>();
		String stop = saving ? "ucm.editor.busy" : null;
		for (Edit edit : edits) {
			if (stop != null) {
				written.add(new Written(edit.id(), null, stop));
				continue;
			}
			Written file = edit.rows() ? saveRows(server, pack, edit) : saveAnimation(server, pack, edit);
			written.add(file);
			if (file.pack() == null) stop = "ucm.editor.skipped";
		}
		finish(server, written, reply);
	}

	// Blockbench may have saved other animations in the meantime
	// base "" overwrites, "null" means a new animation
	private static Written saveAnimation(MinecraftServer server, String pack, Edit edit) {
		String name = edit.name(), base = edit.base();
		JsonObject empty = new JsonObject();
		empty.addProperty("format_version", "1.8.0");
		empty.add("animations", new JsonObject());
		return change(server, pack, edit.id(), ANIMATIONS, base.equals("null") ? empty : null, (file, source, root) -> {
			JsonElement animation = JsonParser.parseString(edit.json());
			if (!(source.get("animations") instanceof JsonObject from) || !(root.get("animations") instanceof JsonObject to)
				|| !from.has(name) && !to.has(name) && !base.equals("null") || Animations.parse(file, name, animation) == null) return "ucm.editor.bad_animation";
			// the game skips a second animation with the same id
			if (!from.has(name) && !to.has(name)
				&& Scripts.current().animation(Animations.parse(file, name, animation).id()) != null) return "ucm.editor.name_taken";
			JsonElement replaced = to.has(name) ? to.get(name) : from.has(name) ? from.get(name) : JsonNull.INSTANCE;
			if (changed(base, replaced, animation)) return CHANGED;
			copyMissing(source, root, from, to);
			to.add(name, animation);
			return null;
		});
	}

	// {} removes the "ucm" entry
	private static Written saveRows(MinecraftServer server, String pack, Edit edit) {
		String name = edit.name();
		return change(server, pack, edit.id(), ANIMATIONS, null, (file, source, root) -> {
			JsonObject rows = JsonParser.parseString(edit.json()).getAsJsonObject();
			if (!(source.get("animations") instanceof JsonObject from) || !(root.get("animations") instanceof JsonObject to)
				|| !from.has(name) && !to.has(name)) return "ucm.editor.bad_rows";
			copyMissing(source, root, from, to);
			JsonObject entries = root.has("ucm") ? root.get("ucm").getAsJsonObject() : new JsonObject();
			if (changed(edit.base(), entries.has(name) ? entries.get(name) : new JsonObject(), rows)) return CHANGED;
			if (rows.isEmpty()) entries.remove(name);
			else entries.add(name, rows);
			if (entries.isEmpty()) root.remove("ucm");
			else root.add("ucm", entries);
			return null;
		});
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

	private record Written(String id, @Nullable String pack, String message, List<LoadError> refused) {
		private Written(String id, @Nullable String pack, String message) {
			this(id, pack, message, List.of());
		}
	}

	private static Written change(MinecraftServer server, String open, String id, Set<String> folders, @Nullable JsonObject empty, Change change) {
		if (!isSafe(id, folders)) return new Written(id, null, empty == null ? "ucm.editor.not_found" : "ucm.editor.bad_id");
		ResourceLocation file = ResourceLocation.parse(id);
		Resource resource = server.getResourceManager().getResource(FILES.idToFile(file)).orElse(null);
		String packId = packFor(server, file, resource, open);
		if (packId == null) return new Written(id, null, "ucm.editor.pack.gone");
		Path pack = packDir(server, packId), path = target(pack, file);
		if (resource == null && empty == null && !Files.exists(path)) return new Written(id, null, "ucm.editor.not_found");
		try {
			Files.createDirectories(path.getParent());
			if (!inside(pack, path) || Files.isSymbolicLink(path)) return new Written(id, null, "ucm.editor.bad_id");
			// the open pack's file can differ from the loaded one (disabled or overridden)
			JsonObject disk = Files.exists(path) ? JsonParser.parseString(Files.readString(path)).getAsJsonObject() : null;
			JsonObject source = resource != null ? JsonParser.parseString(read(resource)).getAsJsonObject() : empty != null ? empty : disk;
			JsonObject root = disk == null ? source : disk;
			String refused = change.apply(file, source, root);
			if (refused != null) return new Written(id, null, refused);
			write(pack, file, pretty(root));
		} catch (JsonParseException | IllegalStateException e) {
			return new Written(id, null, "ucm.editor.bad_json");
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't save {} from the UCM editor to {}", id, path, e);
			return new Written(id, null, "ucm.editor.io_failed");
		}
		return written(id, packId, resource);
	}

	// tables, tags and lang files never go to another pack
	@Nullable
	private static String packFor(MinecraftServer server, ResourceLocation file, @Nullable Resource resource, String open) {
		if (resource != null && !addsUp(file) && folderPack(server, resource.sourcePackId()) != null) return resource.sourcePackId();
		return open.equals(PACK) || EditorPacks.exists(server, open) ? open : null;
	}

	static Path target(Path pack, ResourceLocation file) {
		return pack.resolve(AssetFiles.isAsset(file.getPath()) ? "assets" : "data").resolve(file.getNamespace()).resolve(location(file).getPath()).normalize();
	}

	private static ResourceLocation location(ResourceLocation file) {
		if (AssetFiles.isBinary(file.getPath())) return file;
		return TagFiles.isTag(file.getPath()) || AssetFiles.isLang(file.getPath()) ? file.withSuffix(".json") : FILES.idToFile(file);
	}

	private static void write(Path pack, ResourceLocation file, String text) throws IOException {
		makeMeta(pack, file);
		Files.writeString(target(pack, file), text);
	}

	private static void makeMeta(Path pack, ResourceLocation file) throws IOException {
		Path meta = pack.resolve("pack.mcmeta");
		if (!Files.exists(meta)) Files.writeString(meta, EditorPacks.meta(pack.getFileName().toString(), "UCM scripts made in the editor"));
		else if (AssetFiles.isAsset(file.getPath())) EditorPacks.addFormats(meta);
	}

	private static Written written(String id, String pack, @Nullable Resource resource) {
		return new Written(id, pack, resource == null || resource.sourcePackId().equals(pack) ? "ucm.editor.saved" : "ucm.editor.copied");
	}

	private static void finish(MinecraftServer server, List<Written> written, Consumer<List<Result>> reply) {
		if (written.stream().allMatch(file -> file.pack() == null)) {
			reply.accept(results(server, written));
			return;
		}
		List<String> unloaded = written.stream().filter(file -> file.pack() != null && !loaded(server, file)).map(Written::pack).distinct().toList();
		reload(server, unloaded, () -> reply.accept(results(server, written)), () -> {
			List<File> files = list(server);
			reply.accept(written.stream().map(file -> {
				String message = file.pack() == null ? file.message() : "ucm.editor.reload_failed";
				return new Result(file.id(), false, message, List.of(), files, List.of());
			}).toList());
		});
	}

	// a script reload needs the pack and namespace loaded last time
	private static boolean loaded(MinecraftServer server, Written file) {
		ResourceLocation id = ResourceLocation.parse(file.id());
		return toReload(id, file.pack()).isEmpty() && stack(server, id).stream().anyMatch(resource -> resource.sourcePackId().equals(file.pack()));
	}

	// the game only reads tags again on a full reload
	private static List<String> toReload(ResourceLocation file, String pack) {
		return TagFiles.isTag(file.getPath()) ? List.of(pack) : List.of();
	}

	private static List<Result> results(MinecraftServer server, List<Written> written) {
		List<File> files = list(server);
		return written.stream().map(file -> {
			if (file.pack() == null) return new Result(file.id(), false, file.message(), file.refused(), files, List.of());
			boolean shadowed = !addsUp(ResourceLocation.parse(file.id()))
				&& files.stream().anyMatch(listed -> listed.id().equals(file.id()) && !listed.pack().equals(file.pack()));
			return live(server, file.pack(), file.id(), shadowed ? "ucm.editor.shadowed" : file.message(), files, List.of());
		}).toList();
	}

	// the reload leaves out packs with a broken pack.mcmeta
	private static Result live(MinecraftServer server, String pack, String id, String message, List<File> files, List<String> used) {
		ResourceLocation file = ResourceLocation.parse(id);
		if (!TagFiles.isTag(file.getPath())) return new Result(id, true, message, errors(file), files, used);
		JsonElement json = stack(server, file).stream()
			.filter(copy -> copy.sourcePackId().equals(pack))
			.findFirst()
			.map(copy -> parse(file, copy))
			.orElse(null);
		if (json == null) return new Result(id, false, "ucm.editor.reload_failed", List.of(), files, List.of());
		return new Result(id, true, message, tagErrors(server, file, json), files, used);
	}

	private static List<LoadError> tagErrors(MinecraftServer server, ResourceLocation file, JsonElement json) {
		List<LoadError> errors = TagFiles.check(file, json);
		return errors.isEmpty() ? TagFiles.missing(server.getResourceManager(), file, json) : errors;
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
		Path path = packDir(server, pack);
		return Files.isDirectory(path) ? path : null;
	}

	public static String pretty(JsonElement element) {
		StringWriter out = new StringWriter();
		JsonWriter writer = new JsonWriter(out);
		writer.setIndent("\t");
		GSON.toJson(element, writer);
		return out.toString();
	}

	public static void delete(ServerPlayer player, String pack, String id, Consumer<Result> reply) {
		if (allowed(player)) delete(player.server, pack, id, reply);
		else reply.accept(denied(id));
	}

	public static void delete(MinecraftServer server, String packId, String id, Consumer<Result> reply) {
		if (!isSafe(id, FOLDERS)) {
			reply.accept(fail(server, id, "ucm.editor.bad_id"));
			return;
		}
		if (saving) {
			reply.accept(fail(server, id, "ucm.editor.busy"));
			return;
		}
		ResourceLocation file = ResourceLocation.parse(id);
		Resource resource = edited(server, packId, file);
		if (resource == null || !resource.sourcePackId().equals(packId)) {
			reply.accept(fail(server, id, resource == null ? "ucm.editor.not_found" : "ucm.editor.other_pack"));
			return;
		}
		Path pack = folderPack(server, packId);
		if (pack == null) {
			reply.accept(fail(server, id, "ucm.editor.not_in_pack"));
			return;
		}
		Path path = target(pack, file);
		try {
			if (!Files.exists(path) || !inside(pack, path)) {
				reply.accept(fail(server, id, "ucm.editor.not_in_pack"));
				return;
			}
			SoundEvents sounds = new SoundEvents(pack);
			sounds.removed(file);
			sounds.save(() -> Files.delete(path), () -> {});
		} catch (SoundEvents.Refused e) {
			reply.accept(fail(server, id, e.getMessage()));
			return;
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't delete UCM file {}", path, e);
			reply.accept(fail(server, id, "ucm.editor.io_failed"));
			return;
		}
		reload(server, toReload(file, packId), () -> reply.accept(new Result(id, true, "ucm.editor.deleted", errors(file), list(server), List.of())),
			() -> reply.accept(fail(server, id, "ucm.editor.reload_failed")));
	}

	public static void rename(ServerPlayer player, String from, String to, Consumer<Result> reply) {
		if (allowed(player)) rename(player.server, from, to, reply);
		else reply.accept(denied(to));
	}

	public static void rename(MinecraftServer server, String from, String to, Consumer<Result> reply) {
		String folder = from.substring(0, from.indexOf('/') + 1);
		if (!isSafe(from, FOLDERS) || !isSafe(to, FOLDERS) || !to.startsWith(folder) || to.contains(":" + TagFiles.ITEMS) != from.contains(":" + TagFiles.ITEMS)) {
			reply.accept(fail(server, to, "ucm.editor.bad_id"));
			return;
		}
		if (saving) {
			reply.accept(fail(server, to, "ucm.editor.busy"));
			return;
		}
		List<Resource> stack = stack(server, ResourceLocation.parse(from));
		Resource resource = stack.isEmpty() ? null : stack.getLast();
		String refused = move(server, resource, from, to);
		if (refused != null) {
			reply.accept(fail(server, to, refused));
			return;
		}
		reload(server, toReload(ResourceLocation.parse(from), resource.sourcePackId()),
			() -> reply.accept(live(server, resource.sourcePackId(), to, "ucm.editor.renamed", list(server), FileUsers.of(server, from, to))),
			() -> reply.accept(fail(server, to, "ucm.editor.reload_failed")));
	}

	@Nullable
	private static String move(MinecraftServer server, @Nullable Resource resource, String from, String to) {
		if (resource == null) return "ucm.editor.not_found";
		// a rename would leave the other packs' copies without keys and type
		if (addsUp(ResourceLocation.parse(from)) && stack(server, ResourceLocation.parse(from)).size() > 1) return "ucm.editor.rename.shared";
		Path pack = folderPack(server, resource.sourcePackId());
		if (pack == null) return "ucm.editor.read_only";
		ResourceLocation file = ResourceLocation.parse(to);
		// sounds/a/b.ogg and sounds/a.b.ogg would both be the sound a.b
		if (file.getPath().matches("sounds/.*\\..*\\.ogg")) return "ucm.editor.asset.sound_dot";
		Path source = target(pack, ResourceLocation.parse(from)), path = target(pack, file);
		if (!Files.exists(source)) return "ucm.editor.not_found";
		if (!stack(server, file).isEmpty() || Files.exists(path)) return "ucm.editor.exists";
		try {
			Files.createDirectories(path.getParent());
			if (!inside(pack, source) || !inside(pack, path) || Files.isSymbolicLink(source)) return "ucm.editor.bad_id";
			SoundEvents sounds = new SoundEvents(pack);
			sounds.renamed(ResourceLocation.parse(from), file);
			sounds.save(() -> Files.move(source, path), () -> Files.move(path, source));
		} catch (SoundEvents.Refused e) {
			return e.getMessage();
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't rename {} to {}", source, path, e);
			return "ucm.editor.io_failed";
		}
		return null;
	}

	static Map<ResourceLocation, JsonElement> parsed(MinecraftServer server, Set<String> folders) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		FILES.listMatchingResources(server.getResourceManager()).forEach((location, resource) -> {
			ResourceLocation file = FILES.fileToId(location);
			if (!folders.contains(file.getPath().split("/", 2)[0])) return;
			JsonElement json = parse(file, resource);
			if (json != null) files.put(file, json);
		});
		return files;
	}

	public static List<LoadError> check(MinecraftServer server, String open, String id, String json) {
		ResourceLocation file = ResourceLocation.tryParse(id);
		if (file == null || !isSafe(id, FOLDERS) || AssetFiles.isBinary(file.getPath())) return List.of();
		JsonElement typed;
		try {
			typed = JsonParser.parseString(json);
		} catch (JsonParseException e) {
			return List.of();
		}
		if (TagFiles.isTag(file.getPath())) return tagErrors(server, file, typed);
		if (AssetFiles.isLang(file.getPath())) return AssetFiles.checkLang(file, typed);
		// skips parsing animations (big), their ids are loaded already
		Set<String> folders = new HashSet<>(FOLDERS);
		folders.remove("tables");
		Map<ResourceLocation, JsonElement> files = parsed(server, folders);
		files.put(file, typed);
		Map<ResourceLocation, List<Table.Copy>> tables = file.getPath().startsWith(Table.TABLES) ? Map.of(file, copies(server, open, file, typed)) : Map.of();
		return Scripts.load(files, tables, Scripts.current(), Side.SERVER, server.registryAccess()).errors().stream().filter(error -> error.file().equals(file)).toList();
	}

	private static List<Table.Copy> copies(MinecraftServer server, String open, ResourceLocation file, JsonElement typed) {
		List<Resource> stack = server.getResourceManager().getResourceStack(FILES.idToFile(file));
		String pack = packFor(server, file, edited(server, open, file), open);
		List<Table.Copy> copies = new ArrayList<>();
		boolean swapped = false;
		for (Resource resource : stack) {
			boolean ours = resource.sourcePackId().equals(pack);
			swapped |= ours;
			copies.add(new Table.Copy(resource.sourcePackId(), ours ? typed : parse(file, resource)));
		}
		if (!swapped) copies.add(new Table.Copy(open, typed));
		return copies;
	}

	@Nullable
	static JsonElement parse(ResourceLocation file, Resource resource) {
		try {
			return JsonParser.parseString(read(resource));
		} catch (IOException | JsonParseException e) {
			Constants.LOGGER.debug("Skipped {}, it doesn't parse", file, e);
			return null;
		}
	}

	public static List<LoadError> checkRow(MinecraftServer server, String id, String json, Optional<ValueType> type, Map<String, ValueType> variables) {
		if (!isSafe(id, ANIMATIONS)) return List.of();
		ResourceLocation file = ResourceLocation.parse(id);
		try {
			JsonElement parsed = JsonParser.parseString(json);
			return type.isEmpty() ? Scripts.current().checkRow(file, parsed, variables, server.registryAccess())
				: Scripts.current().checkField(file, parsed, type.get(), variables, server.registryAccess());
		} catch (JsonParseException e) {
			return List.of();
		}
	}

	public static String name(String typed) {
		return typed.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_./-]+", "_").replaceAll("[_.]*/[_./]*", "/").replaceAll("^[_./]+|[_./]+$", "");
	}

	static boolean isSafe(String id, Set<String> folders) {
		int colon = id.indexOf(':');
		if (colon < 0 || id.length() > MAX_ID) return false;
		String namespace = id.substring(0, colon), path = id.substring(colon + 1);
		if (!NAMESPACE.matcher(namespace).matches() || !PATH.matcher(path).matches()) return false;
		String[] segments = path.split("/", -1);
		return segments.length > 1 && folders.contains(segments[0])
			&& (!segments[0].equals("tags") || TagFiles.isTag(path))
			&& (!AssetFiles.FOLDERS.contains(segments[0]) || AssetFiles.isAsset(path))
			&& Stream.concat(Stream.of(namespace), Stream.of(segments)).noneMatch(part -> part.isEmpty() || part.equals(".") || part.equals(".."));
	}

	private static boolean inside(Path pack, Path path) throws IOException {
		return path.getParent().toRealPath().startsWith(pack.toRealPath());
	}

	static Path packDir(MinecraftServer server, String pack) {
		return server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(pack.substring(FOLDER_PACK.length()));
	}

	static void reload(MinecraftServer server, List<String> unloaded, Runnable done, Runnable failed) {
		if (unloaded.isEmpty()) {
			ScriptReloadListener.reload(server);
			done.run();
			return;
		}
		reloadAll(server, unloaded, done, failed);
	}

	static void reloadAll(MinecraftServer server, List<String> more, Runnable done, Runnable failed) {
		PackRepository packs = server.getPackRepository();
		List<String> off = server.getWorldData().getDataConfiguration().dataPacks().getDisabled();
		packs.reload();
		List<String> selected = new ArrayList<>(packs.getSelectedIds());
		for (String pack : more) {
			if (!selected.contains(pack)) selected.add(pack);
		}
		saving = true;
		server.reloadResources(selected).whenComplete((ok, error) -> {
			saving = false;
			if (error == null) {
				forgetNew(server, off);
				done.run();
				return;
			}
			Constants.LOGGER.warn("UCM editor reload failed", error);
			failed.run();
		});
	}

	// new packs would count as disabled and /reload would never enable them
	private static void forgetNew(MinecraftServer server, List<String> off) {
		WorldDataConfiguration config = server.getWorldData().getDataConfiguration();
		List<String> stillOff = config.dataPacks().getDisabled().stream().filter(off::contains).toList();
		DataPackConfig packs = new DataPackConfig(config.dataPacks().getEnabled(), stillOff);
		server.getWorldData().setDataConfiguration(new WorldDataConfiguration(packs, config.enabledFeatures()));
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
