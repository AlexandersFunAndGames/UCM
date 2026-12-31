package com.alexander.ucm.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.InclusiveRange;
import net.minecraft.util.PngInfo;
import net.minecraft.world.level.storage.LevelResource;
import org.apache.commons.io.FileUtils;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NotDirectoryException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

public final class EditorPacks {
	public static final int MAX_NAME = 256, MAX_DESCRIPTION = 512, MAX_ICON = 256 * 1024;
	static boolean importing;
	private static final Map<Map.Entry<Path, PackType>, Overlays> OVERLAYS = new ConcurrentHashMap<>();

	private record Overlays(long changed, List<String> names) {
	}

	public record Pack(String id, String name, String description, String namespace, int files, long icon) {
	}

	public record Made(String id, boolean ok, String message) {
	}

	public record Deleted(String id, String name, boolean ok, String message, List<EditorFiles.File> files) {
	}

	public record Exported(String folder, byte[] zip, String message) {
	}

	public enum Choice {
		ASK, REPLACE, KEEP_BOTH
	}

	public record Imported(String id, boolean ok, String message, List<String> shared, int count) {
		public static Imported refused(String id, String message) {
			return new Imported(id, false, message, List.of(), 0);
		}
	}

	private record Unpacked(String folder, boolean later, @Nullable String refused, @Nullable String broken) {
	}

	public static List<Pack> list(MinecraftServer server) {
		Map<Pack, Long> changed = new HashMap<>();
		try (DirectoryStream<Path> folders = Files.newDirectoryStream(server.getWorldPath(LevelResource.DATAPACK_DIR), EditorPacks::isFolder)) {
			for (Path folder : folders) read(folder, changed);
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't list the world's data packs", e);
		}
		Collection<String> on = server.getPackRepository().getSelectedIds();
		Comparator<Pack> order = Comparator.comparing((Pack pack) -> !on.contains(pack.id()))
			.thenComparing(changed::get, Comparator.reverseOrder())
			.thenComparing(Pack::id);
		return changed.keySet().stream().sorted(order).toList();
	}

	// ids come from the client, only match real folder names
	static boolean exists(MinecraftServer server, String id) {
		try (DirectoryStream<Path> folders = Files.newDirectoryStream(server.getWorldPath(LevelResource.DATAPACK_DIR), EditorPacks::isFolder)) {
			for (Path folder : folders) {
				if (id.equals(EditorFiles.FOLDER_PACK + folder.getFileName())) return isPack(folder);
			}
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't look for the data pack {}", id, e);
		}
		return false;
	}

	static boolean canOpen(MinecraftServer server, String open) {
		return open.equals(EditorFiles.PACK) || exists(server, open);
	}

	private static boolean isPack(Path folder) {
		return Files.isRegularFile(folder.resolve("pack.mcmeta"), LinkOption.NOFOLLOW_LINKS) && (isFolder(folder.resolve("data")) || isFolder(folder.resolve("assets")));
	}

	private static void read(Path folder, Map<Pack, Long> changed) {
		if (!isPack(folder)) return;
		Path meta = folder.resolve("pack.mcmeta");
		Map<String, Integer> files = new TreeMap<>();
		int count = 0;
		AtomicLong newest = new AtomicLong(meta.toFile().lastModified());
		try {
			for (Path namespace : namespaces(folder.resolve("assets"))) files.put(namespace.getFileName().toString(), 0);
			for (Path namespace : namespaces(folder.resolve("data"))) {
				Path scripts = namespace.resolve(Constants.MOD_ID);
				Stream<String> vanilla = Stream.concat(TagFiles.FOLDERS.stream(), Stream.of(DamageFiles.TYPES));
				if (vanilla.anyMatch(kind -> isFolder(namespace.resolve(kind)))) files.put(namespace.getFileName().toString(), 0);
				if (!isFolder(scripts)) continue;
				try (Stream<Path> all = Files.find(scripts, Integer.MAX_VALUE, (path, attributes) -> attributes.isRegularFile() && path.toString().endsWith(".json"))) {
					files.put(namespace.getFileName().toString(), (int) all.count());
				}
			}
			if (files.isEmpty()) return;
			try (Stream<Path> all = Files.find(folder, Integer.MAX_VALUE, (path, attributes) -> {
				if (!attributes.isRegularFile()) return false;
				newest.accumulateAndGet(attributes.lastModifiedTime().toMillis(), Math::max);
				return true;
			})) {
				count = (int) all.count() - 1;
			}
		} catch (IOException | UncheckedIOException e) {
			Constants.LOGGER.warn("Couldn't read the data pack {}", folder, e);
			return;
		}
		String name = folder.getFileName().toString();
		String own = files.containsKey(name) ? name : files.keySet().stream().reduce((a, b) -> files.get(b) > files.get(a) ? b : a).get();
		if (files.get(own) == 0 && ResourceLocation.isValidNamespace(name)) own = name;
		JsonObject root = readMeta(meta);
		String shown = text(root, Constants.MOD_ID, "name", MAX_NAME);
		String description = text(root, "pack", "description", MAX_DESCRIPTION);
		long icon = folder.resolve("pack.png").toFile().lastModified();
		changed.put(new Pack(EditorFiles.FOLDER_PACK + name, shown.isBlank() ? name : shown, description, own, count, icon), newest.get());
	}

	private static List<Path> namespaces(Path in) throws IOException {
		if (!isFolder(in)) return List.of();
		try (Stream<Path> all = Files.list(in)) {
			return all.filter(path -> isFolder(path) && ResourceLocation.isValidNamespace(path.getFileName().toString())).toList();
		}
	}

	private static boolean isFolder(Path path) {
		return Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS);
	}

	private static JsonObject readMeta(Path meta) {
		try {
			return GsonHelper.parse(Files.readString(meta));
		} catch (IOException | JsonParseException e) {
			Constants.LOGGER.debug("Couldn't read {}", meta, e);
			return new JsonObject();
		}
	}

	private static String text(JsonObject root, String section, String key, int max) {
		if (!(root.get(section) instanceof JsonObject in) || !(in.get(key) instanceof JsonPrimitive value) || !value.isString()) return "";
		String text = value.getAsString();
		return text.substring(0, Math.min(max, text.length()));
	}

	public static String folder(String name) {
		String folder = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceFirst("^_", "");
		return folder.substring(0, Math.min(64, folder.length())).replaceFirst("_$", "");
	}

	public static void make(ServerPlayer player, String name, Consumer<Made> reply) {
		if (EditorFiles.allowed(player)) make(player.server, name, reply);
		else reply.accept(new Made("", false, "ucm.editor.no_permission"));
	}

	public static void make(MinecraftServer server, String name, Consumer<Made> reply) {
		String folder = folder(name), id = EditorFiles.FOLDER_PACK + folder;
		if (folder.isEmpty()) {
			reply.accept(new Made("", false, "ucm.editor.pack.bad_name"));
			return;
		}
		if (EditorFiles.saving) {
			reply.accept(new Made(id, false, "ucm.editor.busy"));
			return;
		}
		Path packs = server.getWorldPath(LevelResource.DATAPACK_DIR), pack = packs.resolve(folder);
		try {
			if (find(packs, folder) != null) {
				reply.accept(new Made(id, false, "ucm.editor.pack.taken"));
				return;
			}
			Files.createDirectories(pack.resolve("data").resolve(folder).resolve(Constants.MOD_ID));
			Files.writeString(pack.resolve("pack.mcmeta"), meta(name, ""));
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't create the data pack {}", pack, e);
			reply.accept(new Made(id, false, "ucm.editor.io_failed"));
			return;
		}
		PackMirrors.forget(server, id);
		reply.accept(new Made(id, true, "ucm.editor.pack.made"));
	}

	public static void change(ServerPlayer player, String id, String name, String description, @Nullable byte[] icon, Consumer<Made> reply) {
		if (EditorFiles.allowed(player)) change(player.server, id, name, description, icon, reply);
		else reply.accept(new Made(id, false, "ucm.editor.no_permission"));
	}

	// null icon keeps the old one, empty removes it
	public static void change(MinecraftServer server, String id, String name, String description, @Nullable byte[] icon, Consumer<Made> reply) {
		if (importing || EditorFiles.saving) {
			reply.accept(new Made(id, false, importing ? "ucm.editor.zip.busy" : "ucm.editor.busy"));
			return;
		}
		if (!exists(server, id)) {
			reply.accept(new Made(id, false, "ucm.editor.zip.pack_gone"));
			return;
		}
		if (name.isBlank()) {
			reply.accept(new Made(id, false, "ucm.editor.pack.bad_name"));
			return;
		}
		String bad = icon == null || icon.length == 0 ? null : badIcon(icon);
		if (bad != null) {
			reply.accept(new Made(id, false, bad));
			return;
		}
		Path meta = EditorFiles.packDir(server, id).resolve("pack.mcmeta");
		try {
			JsonObject root = GsonHelper.parse(Files.readString(meta));
			JsonObject pack = GsonHelper.getAsJsonObject(root, "pack"), ucm = GsonHelper.getAsJsonObject(root, Constants.MOD_ID, new JsonObject());
			ucm.addProperty("name", name);
			root.add(Constants.MOD_ID, ucm);
			// don't overwrite a component or long description that wasn't changed
			if (!description.equals(text(root, "pack", "description", MAX_DESCRIPTION))) pack.addProperty("description", description);
			write(meta, EditorFiles.pretty(root) + "\n", icon);
		} catch (JsonParseException e) {
			reply.accept(new Made(id, false, "ucm.editor.zip.bad_meta"));
			return;
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't change {}", meta, e);
			reply.accept(new Made(id, false, "ucm.editor.io_failed"));
			return;
		}
		reply.accept(new Made(id, true, "ucm.editor.pack.changed"));
	}

	@Nullable
	public static String badIcon(byte[] png) {
		if (png.length > MAX_ICON) return "ucm.editor.pack.icon.too_big";
		PngInfo size;
		try {
			size = PngInfo.fromBytes(png);
		} catch (IOException e) {
			return "ucm.editor.pack.icon.not_png";
		}
		if (size.width() < 1 || size.height() < 1) return "ucm.editor.pack.icon.not_png";
		if (size.width() > 512 || size.height() > 512) return "ucm.editor.pack.icon.too_wide";
		return size.width() == size.height() ? null : "ucm.editor.pack.icon.not_square";
	}

	// write both temp files before replacing, a full disk keeps the old ones
	private static void write(Path meta, String text, @Nullable byte[] png) throws IOException {
		Path icon = meta.resolveSibling("pack.png"), newMeta = meta.resolveSibling("pack.mcmeta.tmp"), newIcon = meta.resolveSibling("pack.png.tmp");
		boolean replaced = png != null && png.length > 0;
		try {
			// writing straight to the target would follow a symlink
			Files.writeString(newMeta, text);
			if (replaced) {
				Files.write(newIcon, png);
				Files.move(newIcon, icon, StandardCopyOption.REPLACE_EXISTING);
			} else if (png != null) Files.deleteIfExists(icon);
			Files.move(newMeta, meta, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(newMeta);
			Files.deleteIfExists(newIcon);
		}
	}

	public static void icon(ServerPlayer player, String id, Consumer<byte[]> reply) {
		if (!EditorFiles.allowed(player) || !exists(player.server, id)) return;
		Path icon = EditorFiles.packDir(player.server, id).resolve("pack.png");
		if (!Files.isRegularFile(icon, LinkOption.NOFOLLOW_LINKS)) return;
		offThread(player.server, () -> readIcon(icon), new byte[0], png -> {
			if (badIcon(png) == null) reply.accept(png);
		});
	}

	private static byte[] readIcon(Path icon) {
		try (InputStream in = Files.newInputStream(icon)) {
			return in.readNBytes(MAX_ICON + 1);
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't read {}", icon, e);
			return new byte[0];
		}
	}

	public static void delete(ServerPlayer player, String id, Consumer<Deleted> reply) {
		if (EditorFiles.allowed(player)) delete(player.server, id, reply);
		else reply.accept(new Deleted(id, "", false, "ucm.editor.pack.delete.no_permission", List.of()));
	}

	// moved not deleted, so a wrong click can be undone by hand
	public static void delete(MinecraftServer server, String id, Consumer<Deleted> reply) {
		if (importing || EditorFiles.saving) {
			reply.accept(kept(server, id, importing ? "ucm.editor.zip.busy" : "ucm.editor.busy"));
			return;
		}
		Pack pack = list(server).stream().filter(listed -> listed.id().equals(id)).findFirst().orElse(null);
		if (pack == null) {
			reply.accept(kept(server, id, "ucm.editor.zip.pack_gone"));
			return;
		}
		Path folder = EditorFiles.packDir(server, id), aside;
		List<String> on = List.copyOf(server.getPackRepository().getSelectedIds());
		try {
			aside = moveAside(folder, "ucm_deleted");
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't move the data pack {} to ucm_deleted", folder, e);
			reply.accept(kept(server, id, "ucm.editor.pack.delete.failed"));
			return;
		}
		EditorFiles.reloadAll(server, List.of(), () -> {
			PackMirrors.forget(server, id);
			reply.accept(new Deleted(id, pack.name(), true, "ucm.editor.pack.deleted", EditorFiles.list(server)));
		}, () -> {
			try {
				FileUtils.moveDirectory(aside.toFile(), folder.toFile());
			} catch (IOException e) {
				Constants.LOGGER.warn("Couldn't put {} back", folder, e);
				reply.accept(kept(server, id, "ucm.editor.pack.delete.undo_failed"));
				return;
			}
			// the repository forgot the pack while it was gone, the next reload would disable it
			server.getPackRepository().reload();
			server.getPackRepository().setSelected(on);
			reply.accept(kept(server, id, "ucm.editor.pack.delete.reload_failed"));
		});
	}

	// name picks one animation of a file, "" moves the whole file away
	@Nullable
	static String remove(Path pack, ResourceLocation file, String name) {
		Path path = EditorFiles.target(pack, file);
		try {
			if (!Files.exists(path) || !EditorFiles.inside(pack, path)) return "ucm.editor.not_in_pack";
			JsonObject rest = null;
			if (!name.isEmpty()) {
				JsonObject root = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
				if (!(root.get("animations") instanceof JsonObject animations) || !animations.has(name)) return "ucm.editor.not_found";
				rest = AnimationSaves.without(root, name);
			}
			SoundEvents sounds = new SoundEvents(pack);
			sounds.removed(file);
			Path spot = deletedSpot(pack, path);
			FolderMirror.keep(path);
			if (rest == null) sounds.save(() -> Files.move(path, spot), () -> Files.move(spot, path));
			else {
				Files.copy(path, spot);
				EditorFiles.write(pack, file, EditorFiles.pretty(rest));
			}
		} catch (JsonParseException | IllegalStateException e) {
			return "ucm.editor.bad_json";
		} catch (SoundEvents.Refused e) {
			return e.getMessage();
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't delete UCM file {}", path, e);
			return "ucm.editor.io_failed";
		}
		return null;
	}

	// same place in ucm_deleted as in its pack, numbered when the name is taken
	static Path deletedSpot(Path pack, Path file) throws IOException {
		Path spot = pack.getParent().resolveSibling("ucm_deleted").resolve(pack.getFileName()).resolve(pack.relativize(file));
		Files.createDirectories(spot.getParent());
		String name = spot.getFileName().toString();
		int dot = name.lastIndexOf('.');
		for (int i = 2; Files.exists(spot, LinkOption.NOFOLLOW_LINKS); i++)
			spot = spot.resolveSibling(name.substring(0, dot) + "_" + i + name.substring(dot));
		return spot;
	}

	private static Deleted kept(MinecraftServer server, String id, String message) {
		return new Deleted(id, "", false, message, EditorFiles.list(server));
	}

	// Windows and macOS don't tell My_Zombies from my_zombies
	@Nullable
	private static Path find(Path packs, String folder) throws IOException {
		try (Stream<Path> all = Files.list(packs)) {
			return all.filter(path -> path.getFileName().toString().equalsIgnoreCase(folder)).findFirst().orElse(null);
		}
	}

	static String meta(String name, String description) {
		JsonObject pack = new JsonObject(), ucm = new JsonObject(), root = new JsonObject();
		pack.addProperty("pack_format", SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA));
		addFormats(pack);
		pack.addProperty("description", description);
		ucm.addProperty("name", name);
		root.add("pack", pack);
		root.add(Constants.MOD_ID, ucm);
		return EditorFiles.pretty(root) + "\n";
	}

	// without a range the game warns about a newer pack
	private static void addFormats(JsonObject pack) {
		int format = pack.get("pack_format").getAsInt();
		int data = SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA);
		int resources = SharedConstants.getCurrentVersion().getPackVersion(PackType.CLIENT_RESOURCES);
		InclusiveRange<Integer> both = new InclusiveRange<>(Math.min(format, Math.min(data, resources)), Math.max(format, Math.max(data, resources)));
		pack.add("supported_formats", InclusiveRange.INT.encodeStart(JsonOps.INSTANCE, both).getOrThrow());
	}

	static void addFormats(Path meta) throws IOException {
		JsonObject root = readMeta(meta);
		if (!(root.get("pack") instanceof JsonObject pack) || pack.has("supported_formats") || !GsonHelper.isNumberValue(pack, "pack_format")) return;
		addFormats(pack);
		write(meta, EditorFiles.pretty(root) + "\n", null);
	}

	// the result is dropped if the server stopped, failed is the one for a crash
	static <T> CompletableFuture<T> offThread(MinecraftServer server, Supplier<T> work, T failed, Consumer<T> then) {
		CompletableFuture<T> done = CompletableFuture.supplyAsync(work, Util.ioPool()).exceptionally(e -> {
			Constants.LOGGER.error("Editor work off the server thread crashed", e);
			return failed;
		});
		// async or a quick one runs then before this returns
		done.thenAcceptAsync(result -> server.execute(() -> {
			if (server.isRunning()) then.accept(result);
		}), Util.ioPool());
		return done;
	}

	public static void export(ServerPlayer player, String id, Consumer<Exported> reply) {
		if (EditorFiles.allowed(player)) export(player.server, id, reply);
		else reply.accept(new Exported("", new byte[0], "ucm.editor.zip.no_permission"));
	}

	public static void export(MinecraftServer server, String id, Consumer<Exported> reply) {
		Exported gone = new Exported("", new byte[0], "ucm.editor.zip.pack_gone");
		if (list(server).stream().noneMatch(pack -> pack.id().equals(id))) {
			reply.accept(gone);
			return;
		}
		Path folder = EditorFiles.packDir(server, id);
		Exported failed = new Exported("", new byte[0], "ucm.editor.zip.read_failed");
		offThread(server, () -> zip(folder), failed, exported -> reply.accept(exists(server, id) ? exported : gone));
	}

	private static Exported zip(Path folder) {
		String name = folder.getFileName().toString();
		try {
			return new Exported(name, PackZip.zip(folder), "ucm.editor.zip.exported");
		} catch (PackZip.Refused e) {
			return new Exported(name, new byte[0], e.getMessage());
		} catch (IOException | UncheckedIOException e) {
			Constants.LOGGER.warn("Couldn't export the data pack {}", folder, e);
			return new Exported(name, new byte[0], "ucm.editor.zip.read_failed");
		}
	}

	public static void importZip(ServerPlayer player, String file, byte[] zip, Choice choice, Consumer<Imported> reply) {
		if (EditorFiles.allowed(player)) importZip(player.server, file, zip, choice, reply);
		else reply.accept(Imported.refused("", "ucm.editor.zip.no_permission"));
	}

	public static void importZip(MinecraftServer server, String file, byte[] zip, Choice choice, Consumer<Imported> reply) {
		if (importing || EditorFiles.saving) {
			reply.accept(Imported.refused("", importing ? "ucm.editor.zip.busy" : "ucm.editor.busy"));
			return;
		}
		importing = true;
		Path unpacked = server.getWorldPath(LevelResource.DATAPACK_DIR).resolveSibling("ucm_importing");
		Unpacked failed = new Unpacked("", false, "ucm.editor.zip.write_failed", null);
		offThread(server, () -> unpack(server, file, zip, unpacked), failed, in -> place(server, in, unpacked, choice, imported -> {
			FileUtils.deleteQuietly(unpacked.toFile());
			importing = false;
			reply.accept(imported);
		}));
	}

	private static Unpacked unpack(MinecraftServer server, String file, byte[] zip, Path unpacked) {
		try {
			PackZip.Content content = PackZip.read(zip);
			String broken = brokenDamageType(content.files());
			if (broken != null) return new Unpacked("", false, "ucm.editor.zip.bad_damage_type", broken);
			String folder = folderFor(content, file);
			boolean later = PackZip.hasRegistries(server, content.files().keySet());
			if (later && server.isDedicatedServer()) throw new PackZip.Refused("ucm.editor.zip.by_hand");
			FileUtils.deleteDirectory(unpacked.toFile());
			PackZip.unpack(content.files(), unpacked);
			String listed = "data/[^/]+/(ucm/|" + String.join("|", TagFiles.FOLDERS) + "|" + DamageFiles.TYPES + ").+|assets/[a-z0-9_.-]+/.+";
			if (content.files().keySet().stream().noneMatch(name -> name.matches(listed))) {
				Files.createDirectories(unpacked.resolve("data").resolve(folder).resolve(Constants.MOD_ID));
			}
			return new Unpacked(folder, later, null, null);
		} catch (PackZip.Refused e) {
			return new Unpacked("", false, e.getMessage(), null);
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't unpack {}", file, e);
			return new Unpacked("", false, "ucm.editor.zip.write_failed", null);
		}
	}

	// the file that keeps a pack from being turned on, the world wouldn't open with it
	@Nullable
	static String keptOff(MinecraftServer server, String pack) {
		if (!pack.startsWith(EditorFiles.FOLDER_PACK) || server.getPackRepository().getSelectedIds().contains(pack)) return null;
		Path folder = EditorFiles.packDir(server, pack);
		if (!Files.isDirectory(folder)) return null;
		try (Stream<Path> all = Files.walk(folder)) {
			Set<String> overlays = overlays(folder);
			for (Path file : all.filter(Files::isRegularFile).toList()) {
				String name = folder.relativize(file).toString().replace(File.separatorChar, '/');
				if (PackZip.isPart(name, overlays) && isDamageTypeFile(name) && isBroken(name, Files.readAllBytes(file))) return name;
			}
		} catch (IOException | UncheckedIOException e) {
			Constants.LOGGER.warn("Couldn't check the damage types of {}", folder, e);
		}
		return null;
	}

	// an overlay with the file hides the base folder
	static Path livePath(Path pack, PackType type, ResourceLocation location) {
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
		var read = net.minecraft.server.packs.repository.Pack.readPackMetadata(info, new PathPackResources.PathResourcesSupplier(pack),
			SharedConstants.getCurrentVersion().getPackVersion(type));
		List<String> names = read == null ? List.of() : read.overlays();
		OVERLAYS.put(key, new Overlays(changed, names));
		return names;
	}

	static Set<String> overlays(Path folder) throws IOException {
		try {
			return PackZip.overlays(Files.readAllBytes(folder.resolve("pack.mcmeta")));
		} catch (PackZip.Refused e) {
			// the game skips the overlays too
			return Set.of();
		}
	}

	@Nullable
	private static String brokenDamageType(Map<String, byte[]> files) {
		return files.entrySet().stream()
			.filter(file -> isDamageTypeFile(file.getKey()) && isBroken(file.getKey(), file.getValue()))
			.map(Map.Entry::getKey).findFirst().orElse(null);
	}

	// overlays have their own data folder
	private static boolean isDamageTypeFile(String name) {
		return name.matches("([^/]+/)?data/[^/]+/" + DamageFiles.TYPES + ".+\\.json");
	}

	private static boolean isBroken(String name, byte[] bytes) {
		List<LoadError> errors;
		try {
			errors = DamageFiles.check(Constants.id("check"), JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)));
		} catch (JsonParseException e) {
			return true;
		}
		if (!errors.isEmpty()) Constants.LOGGER.warn("Broken damage type {}: {}", name, errors.getFirst().message());
		return !errors.isEmpty();
	}

	private static String folderFor(PackZip.Content content, String file) throws PackZip.Refused {
		if (content.folder().matches("[\\w-]{1,100}")) return content.folder();
		String folder = folder(content.folder().isEmpty() ? file.replaceFirst("(?i)\\.zip$", "") : content.folder());
		if (folder.isEmpty()) throw new PackZip.Refused("ucm.editor.zip.bad_name");
		return folder;
	}

	private static void place(MinecraftServer server, Unpacked in, Path unpacked, Choice choice, Consumer<Imported> reply) {
		if (in.refused() != null || EditorFiles.saving) {
			List<String> named = in.broken() == null ? List.of() : List.of(in.broken());
			reply.accept(new Imported("", false, in.refused() != null ? in.refused() : "ucm.editor.busy", named, named.size()));
			return;
		}
		Path packs = server.getWorldPath(LevelResource.DATAPACK_DIR), folder, old, aside;
		try {
			folder = packs.resolve(choice == Choice.KEEP_BOTH ? free(packs, in.folder()) : in.folder());
			old = find(packs, folder.getFileName().toString());
			if (old != null && choice == Choice.ASK) {
				reply.accept(Imported.refused(EditorFiles.FOLDER_PACK + in.folder(), "ucm.editor.zip.taken"));
				return;
			}
			aside = old == null ? null : moveAside(old, "ucm_replaced");
			moveIn(unpacked, folder, old, aside);
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't import {}", in.folder(), e);
			reply.accept(Imported.refused("", "ucm.editor.zip.write_failed"));
			return;
		}
		String id = EditorFiles.FOLDER_PACK + folder.getFileName();
		if (old == null) PackMirrors.forget(server, id);
		EditorFiles.reload(server, List.of(id), () -> {
			List<String> shared = EditorFiles.shared(server, id);
			String message = "ucm.editor.zip.imported" + (shared.isEmpty() ? "" : ".shared") + (in.later() ? ".later" : "");
			reply.accept(new Imported(id, true, message, shared.stream().limit(5).toList(), shared.size()));
		}, () -> {
			try {
				putBack(folder, old, aside);
				reply.accept(Imported.refused("", "ucm.editor.zip.reload_failed"));
			} catch (IOException e) {
				Constants.LOGGER.warn("Couldn't remove {}", folder, e);
				reply.accept(Imported.refused(id, "ucm.editor.zip.undo_failed"));
			}
		});
	}

	private static String free(Path packs, String folder) throws IOException {
		String free = folder;
		for (int i = 2; find(packs, free) != null; i++) free = folder + "_" + i;
		return free;
	}

	private static Path moveAside(Path old, String to) throws IOException {
		// moveDirectory throws something else for a file
		if (!Files.isDirectory(old)) throw new NotDirectoryException(old.toString());
		String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path aside = old.getParent().resolveSibling(to).resolve(old.getFileName() + "-" + time);
		Files.createDirectories(aside.getParent());
		if (Files.exists(aside)) throw new FileAlreadyExistsException(aside.toString());
		if (old.toFile().renameTo(aside.toFile())) return aside;
		// rename fails across disks, or when Windows has a file open
		try {
			FileUtils.copyDirectory(old.toFile(), aside.toFile());
		} catch (IOException e) {
			FileUtils.deleteQuietly(aside.toFile());
			throw e;
		}
		try {
			FileUtils.deleteDirectory(old.toFile());
		} catch (IOException e) {
			restore(aside, old);
			FileUtils.deleteQuietly(aside.toFile());
			throw e;
		}
		return aside;
	}

	// only restores what's missing, open files can't be overwritten
	private static void restore(Path copy, Path old) throws IOException {
		try (Stream<Path> all = Files.walk(copy)) {
			for (Path path : all.toList()) {
				Path back = old.resolve(copy.relativize(path));
				if (Files.notExists(back)) Files.copy(path, back, StandardCopyOption.COPY_ATTRIBUTES);
			}
		}
	}

	// datapacks can be a link to another disk, Files.move can't handle that
	private static void moveIn(Path unpacked, Path folder, @Nullable Path old, @Nullable Path aside) throws IOException {
		try {
			FileUtils.moveDirectory(unpacked.toFile(), folder.toFile());
		} catch (IOException e) {
			putBack(folder, old, aside);
			throw e;
		}
	}

	private static void putBack(Path folder, @Nullable Path old, @Nullable Path aside) throws IOException {
		FileUtils.deleteDirectory(folder.toFile());
		if (aside != null) FileUtils.moveDirectory(aside.toFile(), old.toFile());
	}

	private EditorPacks() {
	}
}
