package com.alexander.ucm.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.data.ScriptReloadListener;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.script.Failures;
import com.alexander.ucm.script.ScriptFunction;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.store.DataKey;
import com.alexander.ucm.store.DataTypes;
import com.alexander.ucm.store.Table;
import com.google.common.collect.Sets;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonWriter;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.storage.LevelResource;
import org.apache.commons.lang3.StringUtils;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringWriter;
import java.io.UncheckedIOException;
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
import java.util.concurrent.ConcurrentHashMap;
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
	static final FileToIdConverter FILES = FileToIdConverter.json(Constants.MOD_ID);
	private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]+");
	private static final Pattern PATH = Pattern.compile("[a-z0-9_./-]+");
	static final Set<String> FOLDERS = Set.of("events", "functions", "overrides", "data", "tables", "goals", "ai", "attacks", "keys", "tags", "types", "queries",
		"particles", "effects", "states", "weapons", "textures", "sounds", "lang", "damage_type");
	static final Set<String> ANIMATIONS = Set.of("animations");
	static boolean saving;
	private static final Map<Map.Entry<Path, PackType>, Overlays> OVERLAYS = new ConcurrentHashMap<>();

	private record Overlays(long changed, List<String> names) {
	}

	public record File(String id, String pack, boolean editable, int errors, long changed, Map<String, String> params, Map<String, Long> packs, String returns) {
		public File(String id, String pack, boolean editable, int errors, long changed, Map<String, String> params, Map<String, Long> packs) {
			this(id, pack, editable, errors, changed, params, packs, "");
		}

		public File returning(String type) {
			return new File(id, pack, editable, errors, changed, params, packs, type);
		}

		// copies of these files add up, only the open pack's copy is editable
		public File in(String open) {
			if (packs.isEmpty()) return this;
			boolean ours = packs.containsKey(open);
			return new File(id, ours ? open : pack, ours, errors, ours ? packs.get(open) : changed, params, packs, returns);
		}
	}

	public record Source(String id, String json, boolean editable, List<LoadError> errors, String others, List<LoadError> failures) {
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
			if (id.toString().length() > MAX_ID || path.startsWith("moves/") || TagFiles.isTag(path) || AssetFiles.isAsset(path) || DamageFiles.isDamageType(path)) continue;
			String pack = entry.getValue().sourcePackId();
			int count = (int) errors.stream().filter(error -> error.file().equals(id)).count();
			Map<String, Long> packs = new LinkedHashMap<>();
			if (id.getPath().startsWith(Table.TABLES)) {
				server.getResourceManager().getResourceStack(entry.getKey())
					.forEach(copy -> packs.put(copy.sourcePackId(), lastChanged(server, copy.sourcePackId(), id)));
			}
			files.add(new File(id.toString(), pack, editable.computeIfAbsent(pack, key -> editable(server, key)), count, lastChanged(server, pack, id), params(id), packs)
				.returning(returns(id)));
		}
		for (ResourceLocation id : tags(server)) {
			LinkedHashMap<String, Long> packs = new LinkedHashMap<>();
			List<Resource> copies = server.getResourceManager().getResourceStack(location(id));
			// empty for a namespace added after the last reload
			if (copies.isEmpty()) copies = stack(server, id);
			copies.forEach(copy -> packs.put(copy.sourcePackId(), lastChanged(server, copy.sourcePackId(), id)));
			String pack = packs.lastEntry().getKey();
			files.add(new File(id.toString(), pack, editable.computeIfAbsent(pack, key -> editable(server, key)), 0, packs.get(pack), Map.of(), packs));
		}
		for (ResourceLocation type : DamageFiles.saved(server.getResourceManager())) {
			ResourceLocation id = type.withPrefix(DamageFiles.TYPES);
			if (id.toString().length() > MAX_ID) continue;
			String pack = stack(server, id).getLast().sourcePackId();
			files.add(new File(id.toString(), pack, editable.computeIfAbsent(pack, key -> editable(server, key)), 0, lastChanged(server, pack, id), Map.of(), Map.of()));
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
		for (String folder : TagFiles.FOLDERS) {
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
			Table table = Scripts.current().tables().get(cut(file, Table.TABLES));
			return table == null ? Map.of() : Map.of("keys", table.keys().toString(), "type", table.type().toString());
		}
		Map<String, String> params = new LinkedHashMap<>();
		if (file.getPath().startsWith("data/")) {
			DataKey key = Scripts.current().key(cut(file, "data/"));
			if (key != null) params.put("type", key.type().toString());
		} else if (file.getPath().startsWith(DataTypes.TYPES)) {
			ValueType object = Scripts.current().types().get(cut(file, DataTypes.TYPES));
			if (object != null) object.fields().forEach((name, field) -> params.put(name, field.type().toString()));
		} else if (file.getPath().startsWith(Scripts.FUNCTIONS)) {
			ScriptFunction function = Scripts.current().function(cut(file, Scripts.FUNCTIONS));
			if (function != null) function.params().forEach((name, type) -> params.put(name, type.toString()));
		}
		return params;
	}

	private static String returns(ResourceLocation file) {
		ScriptFunction function = file.getPath().startsWith(Scripts.FUNCTIONS) ? Scripts.current().function(cut(file, Scripts.FUNCTIONS)) : null;
		return function == null || function.returns() == null ? "" : function.returns().toString();
	}

	private static ResourceLocation cut(ResourceLocation file, String prefix) {
		return file.withPath(file.getPath().substring(prefix.length()));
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
		boolean checked = TagFiles.isTag(file.getPath()) || AssetFiles.isLang(file.getPath()) || DamageFiles.isDamageType(file.getPath());
		List<LoadError> errors = checked ? check(server, open, id, json) : errors(file);
		return new Source(id, json, ours && editable(server, pack), errors, others(server, file, pack), Failures.of(file));
	}

	@Nullable
	private static Resource edited(MinecraftServer server, String open, ResourceLocation file) {
		List<Resource> stack = stack(server, file);
		if (stack.isEmpty()) return null;
		if (!addsUp(file)) return stack.getLast();
		return stack.stream().filter(resource -> resource.sourcePackId().equals(open)).findFirst().orElse(stack.getLast());
	}

	static List<Resource> stack(MinecraftServer server, ResourceLocation file) {
		if (AssetFiles.isAsset(file.getPath())) return packStack(server, PackType.CLIENT_RESOURCES, location(file));
		// a new namespace would only show up after a full reload
		if (DamageFiles.isDamageType(file.getPath()) || TagFiles.isTag(file.getPath())) return packStack(server, PackType.SERVER_DATA, location(file));
		return server.getResourceManager().getResourceStack(location(file));
	}

	// the server's ResourceManager only reads data, not assets
	private static List<Resource> packStack(MinecraftServer server, PackType type, ResourceLocation location) {
		List<Resource> stack = new ArrayList<>();
		folderPacks(server).forEach(pack -> {
			IoSupplier<InputStream> file = pack.getResource(type, location);
			// these packs have the data overlays, the client picks its own for assets
			if (type == PackType.CLIENT_RESOURCES) {
				Path live = livePath(packDir(server, pack.packId()), type, location);
				if (Files.isRegularFile(live)) file = IoSupplier.create(live);
			}
			if (file != null) stack.add(new Resource(pack, file));
		});
		return stack;
	}

	private static String others(MinecraftServer server, ResourceLocation file, String pack) {
		if (!file.getPath().startsWith(Table.TABLES)) return "";
		JsonObject others = new JsonObject(), entries = new JsonObject();
		Table table = Scripts.current().tables().get(cut(file, Table.TABLES));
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
		finish(server, addTable(server, pack, id), reply);
	}

	private static Written addTable(MinecraftServer server, String open, String id) {
		if (!isSafe(id, Set.of("tables"))) return new Written(id, null, "ucm.editor.bad_id");
		if (saving) return new Written(id, null, "ucm.editor.busy");
		ResourceLocation file = ResourceLocation.parse(id);
		if (server.getResourceManager().getResource(FILES.idToFile(file)).isEmpty()) return new Written(id, null, "ucm.editor.not_found");
		if (!EditorPacks.canOpen(server, open)) return new Written(id, null, "ucm.editor.pack.gone");
		Written off = keptOff(server, open, id);
		if (off != null) return off;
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
		finish(server, saveScript(server, pack, id, json, base), reply);
	}

	// written as typed to keep formatting, base "null" means a new file
	private static Written saveScript(MinecraftServer server, String open, String id, String json, String base) {
		if (!isSafe(id, FOLDERS)) return new Written(id, null, "ucm.editor.bad_id");
		if (json.getBytes(StandardCharsets.UTF_8).length > MAX_JSON) return new Written(id, null, "ucm.editor.too_large");
		JsonObject parsed = object(json);
		if (parsed == null) return new Written(id, null, "ucm.editor.bad_json");
		if (saving) return new Written(id, null, "ucm.editor.busy");
		ResourceLocation file = ResourceLocation.parse(id);
		if (AssetFiles.isBinary(file.getPath())) return new Written(id, null, "ucm.editor.bad_id");
		boolean fresh = base.equals("null"), tag = TagFiles.isTag(file.getPath()), lang = AssetFiles.isLang(file.getPath());
		boolean damage = DamageFiles.isDamageType(file.getPath());
		List<LoadError> refused = tag ? TagFiles.check(file, parsed)
			: lang ? AssetFiles.checkLang(file, parsed)
			: damage ? DamageFiles.check(file, parsed) : List.of();
		if (!refused.isEmpty()) {
			String message = tag ? "ucm.editor.bad_tag" : lang ? "ucm.editor.asset.bad_lang" : "ucm.editor.bad_damage_type";
			return new Written(id, null, message, refused, List.of());
		}
		// a new tag or lang file adds to what other packs have
		Resource resource = fresh && (tag || lang) ? null : edited(server, open, file);
		String packId = packFor(server, file, resource, open);
		if (packId == null) return new Written(id, null, "ucm.editor.pack.gone");
		Written off = keptOff(server, packId, id);
		if (off != null) return off;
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
		finish(server, saveUpload(server, pack, id, bytes, subtitle, event), reply);
	}

	private static Written saveUpload(MinecraftServer server, String open, String id, byte[] bytes, String subtitle, String event) {
		if (!isSafe(id, AssetFiles.FOLDERS)) return new Written(id, null, "ucm.editor.bad_id");
		ResourceLocation file = ResourceLocation.parse(id);
		if (!EditorPacks.canOpen(server, open)) return new Written(id, null, "ucm.editor.pack.gone");
		if (Files.exists(target(packDir(server, open), file)) || !stack(server, file).isEmpty()) return new Written(id, null, "ucm.editor.exists");
		return saveBytes(server, open, file, bytes, subtitle, event, null);
	}

	public static void copy(ServerPlayer player, String pack, String from, String to, Consumer<Result> reply) {
		if (allowed(player)) copy(player.server, pack, from, to, reply);
		else reply.accept(denied(to));
	}

	public static void copy(MinecraftServer server, String pack, String from, String to, Consumer<Result> reply) {
		finish(server, copyAsset(server, pack, from, to), reply);
	}

	private static Written copyAsset(MinecraftServer server, String open, String from, String to) {
		if (!isSafe(from, AssetFiles.FOLDERS) || !isSafe(to, AssetFiles.FOLDERS)) return new Written(to, null, "ucm.editor.bad_id");
		if (!EditorPacks.canOpen(server, open)) return new Written(to, null, "ucm.editor.pack.gone");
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
		Written off = keptOff(server, open, id);
		if (off != null) return off;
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

	public static void changeSound(ServerPlayer player, String pack, String id, String event, String subtitle, List<String> loaded,
		List<String> names, Consumer<Result> reply) {
		if (allowed(player)) changeSound(player.server, pack, id, event, subtitle, loaded, names, reply);
		else reply.accept(denied(id));
	}

	public static void changeSound(MinecraftServer server, String pack, String id, String event, String subtitle, List<String> loaded,
		List<String> names, Consumer<Result> reply) {
		finish(server, saveSound(server, pack, id, event, subtitle, loaded, names), reply);
	}

	// loaded is the name list the page showed
	private static Written saveSound(MinecraftServer server, String open, String id, String event, String subtitle, List<String> loaded,
		List<String> names) {
		if (!isSafe(id, AssetFiles.FOLDERS) || !id.contains(":sounds/")) return new Written(id, null, "ucm.editor.bad_id");
		if (!EditorPacks.canOpen(server, open)) return new Written(id, null, "ucm.editor.pack.gone");
		if (saving) return new Written(id, null, "ucm.editor.busy");
		ResourceLocation file = ResourceLocation.parse(id);
		Written off = keptOff(server, open, id);
		if (off != null) return off;
		Path pack = packDir(server, open);
		try {
			SoundEvents sounds = new SoundEvents(pack);
			if (!sounds.names(file.getNamespace(), event).equals(loaded)) return new Written(id, null, "ucm.editor.asset.sound_changed");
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

	public static void changeDeathMessage(ServerPlayer player, String pack, String id, String text, Consumer<Result> reply) {
		if (allowed(player)) finish(player.server, saveDeathMessage(player.server, pack, id, text), reply);
		else reply.accept(denied(id));
	}

	// the result carries the lang file, the open damage type keeps its unsaved state
	private static Written saveDeathMessage(MinecraftServer server, String open, String id, String text) {
		if (!DeathMessages.isDamageType(id)) return new Written(id, null, "ucm.editor.bad_id");
		ResourceLocation file = ResourceLocation.parse(id);
		ResourceLocation lang = file.withPath("lang/en_us");
		if (!EditorPacks.canOpen(server, open)) return new Written(lang.toString(), null, "ucm.editor.pack.gone");
		if (saving) return new Written(lang.toString(), null, "ucm.editor.busy");
		Written off = keptOff(server, open, lang.toString());
		if (off != null) return off;
		Path pack = packDir(server, open);
		try {
			DeathMessages messages = new DeathMessages(pack);
			messages.change(file, text);
			makeMeta(pack, lang);
			messages.save();
		} catch (PackJson.Refused e) {
			return new Written(lang.toString(), null, e.getMessage(), List.of(), e.named);
		} catch (IOException | UncheckedIOException e) {
			Constants.LOGGER.warn("Couldn't change the death message of {}", id, e);
			return new Written(lang.toString(), null, "ucm.editor.io_failed");
		}
		return new Written(lang.toString(), open, "ucm.editor.saved");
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
			Written file = edit.rows() ? AnimationSaves.rows(server, pack, edit) : AnimationSaves.animation(server, pack, edit);
			written.add(file);
			if (file.pack() == null) stop = "ucm.editor.skipped";
		}
		finish(server, written, reply);
	}

	static boolean changed(String base, JsonElement disk, JsonElement saving) {
		return !base.isEmpty() && !JsonParser.parseString(base).equals(disk) && !saving.equals(disk);
	}

	private static boolean changed(String base, String disk, String saving) {
		try {
			return changed(base, JsonParser.parseString(disk), JsonParser.parseString(saving));
		} catch (JsonParseException e) {
			return !base.isEmpty() && !base.equals(disk) && !saving.equals(disk);
		}
	}

	record Written(String id, @Nullable String pack, String message, List<LoadError> refused, List<String> used) {
		Written(String id, @Nullable String pack, String message) {
			this(id, pack, message, List.of(), List.of());
		}
	}

	// saving turns the pack on, not with a damage type the world can't open with
	@Nullable
	static Written keptOff(MinecraftServer server, String pack, String id) {
		String broken = EditorPacks.keptOff(server, pack);
		if (broken == null) return null;
		return new Written(id, null, "ucm.editor.pack.broken_damage_type", List.of(), List.of(StringUtils.abbreviate(broken, MAX_ID)));
	}

	// tables, tags and lang files never go to another pack
	@Nullable
	static String packFor(MinecraftServer server, ResourceLocation file, @Nullable Resource resource, String open) {
		if (resource != null && !addsUp(file) && folderPack(server, resource.sourcePackId()) != null) return resource.sourcePackId();
		return EditorPacks.canOpen(server, open) ? open : null;
	}

	static Path target(Path pack, ResourceLocation file) {
		return livePath(pack, AssetFiles.isAsset(file.getPath()) ? PackType.CLIENT_RESOURCES : PackType.SERVER_DATA, location(file));
	}

	// an overlay with the file hides the base folder
	private static Path livePath(Path pack, PackType type, ResourceLocation location) {
		Path inside = Path.of(type.getDirectory(), location.getNamespace(), location.getPath());
		for (String overlay : overlays(pack, type).reversed()) {
			Path path = pack.resolve(overlay).resolve(inside);
			if (Files.isRegularFile(path)) return path.normalize();
		}
		return pack.resolve(inside).normalize();
	}

	private static List<String> overlays(Path pack, PackType type) {
		Path meta = pack.resolve("pack.mcmeta");
		if (!Files.isRegularFile(meta)) return List.of();
		long changed = meta.toFile().lastModified();
		Map.Entry<Path, PackType> key = Map.entry(pack, type);
		Overlays known = OVERLAYS.get(key);
		if (known != null && known.changed() == changed) return known.names();
		PackLocationInfo info = new PackLocationInfo(pack.getFileName().toString(), Component.empty(), PackSource.WORLD, Optional.empty());
		Pack.Metadata read = Pack.readPackMetadata(info, new PathPackResources.PathResourcesSupplier(pack), SharedConstants.getCurrentVersion().getPackVersion(type));
		List<String> names = read == null ? List.of() : read.overlays();
		OVERLAYS.put(key, new Overlays(changed, names));
		return names;
	}

	private static ResourceLocation location(ResourceLocation file) {
		if (AssetFiles.isBinary(file.getPath())) return file;
		boolean vanilla = TagFiles.isTag(file.getPath()) || DamageFiles.isDamageType(file.getPath());
		return vanilla || AssetFiles.isLang(file.getPath()) ? file.withSuffix(".json") : FILES.idToFile(file);
	}

	static void write(Path pack, ResourceLocation file, String text) throws IOException {
		makeMeta(pack, file);
		PackJson.replace(target(pack, file), text);
	}

	private static void makeMeta(Path pack, ResourceLocation file) throws IOException {
		Path meta = pack.resolve("pack.mcmeta");
		if (!Files.exists(meta)) PackJson.replace(meta, EditorPacks.meta(pack.getFileName().toString(), "UCM scripts made in the editor"));
		else if (AssetFiles.isAsset(file.getPath())) EditorPacks.addFormats(meta);
	}

	static Written written(String id, String pack, @Nullable Resource resource) {
		if (DamageFiles.isDamageType(ResourceLocation.parse(id).getPath())) return new Written(id, pack, "ucm.editor.damage_type.saved");
		return new Written(id, pack, resource == null || resource.sourcePackId().equals(pack) ? "ucm.editor.saved" : "ucm.editor.copied");
	}

	private static void finish(MinecraftServer server, Written written, Consumer<Result> reply) {
		finish(server, List.of(written), results -> reply.accept(results.getFirst()));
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
			if (file.pack() == null) return new Result(file.id(), false, file.message(), file.refused(), files, file.used());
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
		return errors.isEmpty() ? TagFiles.missing(server.getResourceManager(), server.registryAccess(), file, json) : errors;
	}

	static String read(Resource resource) throws IOException {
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

	public static List<String> users(MinecraftServer server, String id, String name) {
		return isSafe(id, ANIMATIONS) ? FileUsers.animation(server, ResourceLocation.parse(id), name) : List.of();
	}

	public static void delete(ServerPlayer player, String pack, String id, Consumer<Result> reply) {
		delete(player, pack, id, "", reply);
	}

	// name picks one animation of a file, "" deletes the whole file
	public static void delete(ServerPlayer player, String pack, String id, String name, Consumer<Result> reply) {
		if (allowed(player)) delete(player.server, pack, id, name, reply);
		else reply.accept(denied(id));
	}

	public static void delete(MinecraftServer server, String pack, String id, Consumer<Result> reply) {
		delete(server, pack, id, "", reply);
	}

	public static void delete(MinecraftServer server, String packId, String id, String name, Consumer<Result> reply) {
		if (!isSafe(id, name.isEmpty() ? Sets.union(FOLDERS, ANIMATIONS) : ANIMATIONS)) {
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
		// gone from the game only when no other pack has it
		if (DamageFiles.isDamageType(file.getPath())
			&& server.getResourceManager().getResourceStack(location(file)).stream().allMatch(copy -> copy.sourcePackId().equals(packId))) {
			List<String> tags = FileUsers.requiring(server, file);
			if (!tags.isEmpty()) {
				reply.accept(new Result(id, false, "ucm.editor.damage_type.delete.required", List.of(), list(server), tags));
				return;
			}
		}
		// has to be read before the animation is gone
		List<ResourceLocation> goals = file.getPath().startsWith("animations/") ? FileUsers.starterGoals(server, file, name) : List.of();
		String refused = EditorPacks.remove(pack, file, name);
		if (refused == null) goals.forEach(goal -> EditorPacks.remove(pack, goal, ""));
		if (refused != null) {
			reply.accept(fail(server, id, refused));
			return;
		}
		String deleted = DamageFiles.isDamageType(file.getPath()) ? "ucm.editor.damage_type.deleted" : "ucm.editor.deleted";
		reload(server, toReload(file, packId), () -> reply.accept(new Result(id, true, deleted, errors(file), list(server), List.of())),
			() -> reply.accept(fail(server, id, "ucm.editor.reload_failed")));
	}

	public static List<String> starterGoals(MinecraftServer server, String id, String name) {
		return isSafe(id, ANIMATIONS) ? FileUsers.starterGoals(server, ResourceLocation.parse(id), name).stream().map(ResourceLocation::toString).toList() : List.of();
	}

	public static void rename(ServerPlayer player, String from, String to, Consumer<Result> reply) {
		if (allowed(player)) rename(player.server, from, to, reply);
		else reply.accept(denied(to));
	}

	public static void rename(MinecraftServer server, String from, String to, Consumer<Result> reply) {
		String folder = from.substring(0, from.indexOf('/') + 1);
		if (!isSafe(from, FOLDERS) || !isSafe(to, FOLDERS) || !to.startsWith(folder)
			|| !TagFiles.folder(ResourceLocation.parse(to).getPath()).equals(TagFiles.folder(ResourceLocation.parse(from).getPath()))) {
			reply.accept(fail(server, to, "ucm.editor.bad_id"));
			return;
		}
		if (saving) {
			reply.accept(fail(server, to, "ucm.editor.busy"));
			return;
		}
		List<Resource> stack = stack(server, ResourceLocation.parse(from));
		Resource resource = stack.isEmpty() ? null : stack.getLast();
		boolean damage = DamageFiles.isDamageType(ResourceLocation.parse(from).getPath());
		if (damage && resource != null) {
			JsonElement json = parse(ResourceLocation.parse(from), resource);
			List<LoadError> errors = DamageFiles.check(ResourceLocation.parse(from), json == null ? JsonNull.INSTANCE : json);
			if (!errors.isEmpty()) {
				reply.accept(new Result(to, false, "ucm.editor.bad_damage_type", errors, list(server), List.of()));
				return;
			}
		}
		String refused = move(server, resource, from, to);
		if (refused != null) {
			reply.accept(fail(server, to, refused));
			return;
		}
		reload(server, toReload(ResourceLocation.parse(from), resource.sourcePackId()),
			() -> reply.accept(live(server, resource.sourcePackId(), to, damage ? "ucm.editor.damage_type.renamed" : "ucm.editor.renamed",
				list(server), FileUsers.of(server, from, to))),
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
		if (DamageFiles.isDamageType(file.getPath())) return DamageFiles.check(file, typed);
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

	static boolean inside(Path pack, Path path) throws IOException {
		return path.getParent().toRealPath().startsWith(pack.toRealPath());
	}

	public static boolean saving() {
		return saving;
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

	@Nullable
	private static JsonObject object(String json) {
		try {
			return JsonParser.parseString(json) instanceof JsonObject object ? object : null;
		} catch (JsonParseException e) {
			return null;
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
