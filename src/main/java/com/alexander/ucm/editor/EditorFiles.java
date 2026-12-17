package com.alexander.ucm.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;

public final class EditorFiles {
	public static final String PACK = "file/ucm";
	public static final int MAX_ID = 256;
	public static final int MAX_JSON = 262144;
	private static final FileToIdConverter FILES = FileToIdConverter.json(Constants.MOD_ID);
	private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]+");
	private static final Pattern PATH = Pattern.compile("[a-z0-9_./-]+");
	private static final Set<String> FOLDERS = Set.of("events", "functions", "overrides", "data", "goals", "ai");
	private static boolean saving;

	public record File(String id, String pack, boolean editable, int errors) {
	}

	public record Source(String id, String json, boolean editable, List<LoadError> errors) {
	}

	public record Result(String id, boolean ok, String message, List<LoadError> errors, List<File> files) {
	}

	public static boolean allowed(ServerPlayer player) {
		return player.hasPermissions(2);
	}

	public static void reset() {
		saving = false;
	}

	public static List<File> list(MinecraftServer server) {
		List<LoadError> errors = Scripts.current().errors();
		List<File> files = new ArrayList<>();
		for (Map.Entry<ResourceLocation, Resource> entry : FILES.listMatchingResources(server.getResourceManager()).entrySet()) {
			ResourceLocation id = FILES.fileToId(entry.getKey());
			if (id.toString().length() > MAX_ID) continue;
			String pack = entry.getValue().sourcePackId();
			int count = (int) errors.stream().filter(error -> error.file().equals(id)).count();
			files.add(new File(id.toString(), pack, pack.equals(PACK), count));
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
		try (InputStream in = resource.open()) {
			json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't read UCM file {}", id, e);
			return null;
		}
		return new Source(id, json, resource.sourcePackId().equals(PACK), errors(file));
	}

	public static void save(ServerPlayer player, String id, String json, Consumer<Result> reply) {
		if (allowed(player)) save(player.server, id, json, reply);
	}

	public static void save(MinecraftServer server, String id, String json, Consumer<Result> reply) {
		Path path = path(server, id);
		if (path == null) {
			reply.accept(fail(server, id, "ucm.editor.bad_id"));
			return;
		}
		if (json.getBytes(StandardCharsets.UTF_8).length > MAX_JSON) {
			reply.accept(fail(server, id, "ucm.editor.too_large"));
			return;
		}
		if (!isObject(json)) {
			reply.accept(fail(server, id, "ucm.editor.bad_json"));
			return;
		}
		if (saving) {
			reply.accept(fail(server, id, "ucm.editor.busy"));
			return;
		}
		try {
			Files.createDirectories(path.getParent());
			if (!insidePack(server, path) || Files.isSymbolicLink(path)) {
				reply.accept(fail(server, id, "ucm.editor.bad_id"));
				return;
			}
			Path meta = packDir(server).resolve("pack.mcmeta");
			if (!Files.exists(meta)) Files.writeString(meta, packMeta());
			Files.writeString(path, json);
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't save UCM file {}", path, e);
			reply.accept(fail(server, id, "ucm.editor.io_failed"));
			return;
		}
		reload(server, id, "ucm.editor.saved", result -> reply.accept(!result.ok() || isEditable(result, id) ? result
			: new Result(id, false, "ucm.editor.shadowed", result.errors(), result.files())));
	}

	public static void delete(ServerPlayer player, String id, Consumer<Result> reply) {
		if (allowed(player)) delete(player.server, id, reply);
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
			if (!Files.exists(path.getParent()) || !insidePack(server, path) || !Files.deleteIfExists(path)) {
				reply.accept(fail(server, id, "ucm.editor.not_in_pack"));
				return;
			}
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't delete UCM file {}", path, e);
			reply.accept(fail(server, id, "ucm.editor.io_failed"));
			return;
		}
		reload(server, id, "ucm.editor.deleted", reply);
	}

	@Nullable
	public static Path path(MinecraftServer server, String id) {
		int colon = id.indexOf(':');
		if (colon < 0 || id.length() > MAX_ID) return null;
		String namespace = id.substring(0, colon), path = id.substring(colon + 1);
		if (!NAMESPACE.matcher(namespace).matches() || !PATH.matcher(path).matches()) return null;
		String[] segments = path.split("/", -1);
		if (segments.length < 2 || !FOLDERS.contains(segments[0])) return null;
		for (String segment : segments) {
			if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) return null;
		}
		Path data = packDir(server).resolve("data").toAbsolutePath().normalize();
		Path file = data.resolve(namespace).resolve(Constants.MOD_ID).resolve(path + ".json").normalize();
		return file.startsWith(data) ? file : null;
	}

	private static boolean insidePack(MinecraftServer server, Path path) throws IOException {
		return path.getParent().toRealPath().startsWith(packDir(server).toRealPath());
	}

	private static Path packDir(MinecraftServer server) {
		return server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(Constants.MOD_ID);
	}

	private static String packMeta() {
		int format = SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA);
		return "{\n\t\"pack\": {\n\t\t\"pack_format\": " + format + ",\n\t\t\"description\": \"UCM scripts made in the editor\"\n\t}\n}\n";
	}

	private static boolean isEditable(Result result, String id) {
		return result.files().stream().anyMatch(file -> file.id().equals(id) && file.editable());
	}

	private static void reload(MinecraftServer server, String id, String message, Consumer<Result> reply) {
		PackRepository packs = server.getPackRepository();
		packs.reload();
		List<String> selected = new ArrayList<>(packs.getSelectedIds());
		if (!selected.contains(PACK)) selected.add(PACK);
		saving = true;
		server.reloadResources(selected).whenComplete((done, error) -> {
			saving = false;
			if (error != null) {
				Constants.LOGGER.warn("UCM editor reload failed", error);
				reply.accept(fail(server, id, "ucm.editor.reload_failed"));
				return;
			}
			reply.accept(new Result(id, true, message, errors(ResourceLocation.parse(id)), list(server)));
		});
	}

	private static boolean isObject(String json) {
		try {
			return JsonParser.parseString(json).isJsonObject();
		} catch (JsonParseException e) {
			return false;
		}
	}

	private static List<LoadError> errors(ResourceLocation file) {
		return Scripts.current().errors().stream().filter(error -> error.file().equals(file)).toList();
	}

	public static Result fail(MinecraftServer server, String id, String message) {
		return new Result(id, false, message, List.of(), list(server));
	}

	private EditorFiles() {
	}
}
