package com.alexander.ucm.editor;

import com.alexander.ucm.Constants;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.SharedConstants;
import net.minecraft.Util;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.level.storage.LevelResource;
import org.apache.commons.io.FileUtils;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.UncheckedIOException;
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
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

public final class EditorPacks {
	public static final int MAX_NAME = 256;
	static final String UNNAMED = "UCM scripts made in the editor";
	static boolean importing;

	public record Pack(String id, String name, String namespace, int files) {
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

	private record Unpacked(String folder, boolean later, @Nullable String refused) {
	}

	public static List<Pack> list(MinecraftServer server) {
		Map<Pack, Long> changed = new HashMap<>();
		try (DirectoryStream<Path> folders = Files.newDirectoryStream(server.getWorldPath(LevelResource.DATAPACK_DIR), EditorPacks::isFolder)) {
			for (Path folder : folders) read(folder, changed);
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't list the world's data packs", e);
		}
		Collection<String> on = server.getPackRepository().getSelectedIds();
		return changed.keySet().stream().sorted(Comparator.comparing((Pack pack) -> !on.contains(pack.id())).thenComparing(changed::get, Comparator.reverseOrder()).thenComparing(Pack::id)).toList();
	}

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

	private static boolean isPack(Path folder) {
		return Files.isRegularFile(folder.resolve("pack.mcmeta"), LinkOption.NOFOLLOW_LINKS) && isFolder(folder.resolve("data"));
	}

	private static void read(Path folder, Map<Pack, Long> changed) {
		if (!isPack(folder)) return;
		Path meta = folder.resolve("pack.mcmeta");
		Map<String, Integer> files = new TreeMap<>();
		int count = 0;
		AtomicLong newest = new AtomicLong(meta.toFile().lastModified());
		try (DirectoryStream<Path> namespaces = Files.newDirectoryStream(folder.resolve("data"), EditorPacks::isFolder)) {
			for (Path namespace : namespaces) {
				Path scripts = namespace.resolve(Constants.MOD_ID);
				if (!isFolder(scripts) || !ResourceLocation.isValidNamespace(namespace.getFileName().toString())) continue;
				try (Stream<Path> all = Files.find(scripts, Integer.MAX_VALUE, (path, attributes) -> {
					if (!attributes.isRegularFile() || !path.toString().endsWith(".json")) return false;
					newest.accumulateAndGet(attributes.lastModifiedTime().toMillis(), Math::max);
					return true;
				})) {
					files.put(namespace.getFileName().toString(), (int) all.count());
				}
			}
			if (files.isEmpty()) return;
			try (Stream<Path> all = Files.find(folder, Integer.MAX_VALUE, (path, attributes) -> attributes.isRegularFile())) {
				count = (int) all.count() - 1;
			}
		} catch (IOException | UncheckedIOException e) {
			Constants.LOGGER.warn("Couldn't read the data pack {}", folder, e);
			return;
		}
		String name = folder.getFileName().toString();
		String own = files.containsKey(name) ? name : files.keySet().stream().reduce((a, b) -> files.get(b) > files.get(a) ? b : a).get();
		if (files.get(own) == 0 && ResourceLocation.isValidNamespace(name)) own = name;
		changed.put(new Pack(EditorFiles.FOLDER_PACK + name, name(meta, name), own, count), newest.get());
	}

	private static boolean isFolder(Path path) {
		return Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS);
	}

	private static String name(Path meta, String folder) {
		try {
			if (!(JsonParser.parseString(Files.readString(meta)) instanceof JsonObject root) || !(root.get("pack") instanceof JsonObject pack)
				|| !(pack.get("description") instanceof JsonPrimitive text) || !text.isString()) return folder;
			String name = text.getAsString();
			if (name.isBlank() || name.equals(UNNAMED)) return folder;
			return name.substring(0, Math.min(MAX_NAME, name.length()));
		} catch (IOException | JsonParseException e) {
			Constants.LOGGER.debug("Couldn't read {}", meta, e);
			return folder;
		}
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
		Path packs = server.getWorldPath(LevelResource.DATAPACK_DIR), pack = packs.resolve(folder);
		try {
			if (find(packs, folder) != null) {
				reply.accept(new Made(id, false, "ucm.editor.pack.taken"));
				return;
			}
			Files.createDirectories(pack.resolve("data").resolve(folder).resolve(Constants.MOD_ID));
			Files.writeString(pack.resolve("pack.mcmeta"), meta(name));
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't make the data pack {}", pack, e);
			reply.accept(new Made(id, false, "ucm.editor.io_failed"));
			return;
		}
		reply.accept(new Made(id, true, "ucm.editor.pack.made"));
	}

	public static void delete(ServerPlayer player, String id, Consumer<Deleted> reply) {
		if (EditorFiles.allowed(player)) delete(player.server, id, reply);
		else reply.accept(new Deleted(id, "", false, "ucm.editor.pack.delete.no_permission", List.of()));
	}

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
		Path folder = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(id.substring(EditorFiles.FOLDER_PACK.length())), aside;
		List<String> on = List.copyOf(server.getPackRepository().getSelectedIds());
		try {
			aside = moveAside(folder, "ucm_deleted");
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't move the data pack {} to ucm_deleted", folder, e);
			reply.accept(kept(server, id, "ucm.editor.pack.delete.failed"));
			return;
		}
		EditorFiles.reloadAll(server, List.of(), () -> reply.accept(new Deleted(id, pack.name(), true, "ucm.editor.pack.deleted", EditorFiles.list(server))), () -> {
			try {
				FileUtils.moveDirectory(aside.toFile(), folder.toFile());
			} catch (IOException e) {
				Constants.LOGGER.warn("Couldn't put {} back", folder, e);
				reply.accept(kept(server, id, "ucm.editor.pack.delete.undo_failed"));
				return;
			}
			server.getPackRepository().reload();
			server.getPackRepository().setSelected(on);
			reply.accept(kept(server, id, "ucm.editor.pack.delete.reload_failed"));
		});
	}

	private static Deleted kept(MinecraftServer server, String id, String message) {
		return new Deleted(id, "", false, message, EditorFiles.list(server));
	}

	@Nullable
	private static Path find(Path packs, String folder) throws IOException {
		try (Stream<Path> all = Files.list(packs)) {
			return all.filter(path -> path.getFileName().toString().equalsIgnoreCase(folder)).findFirst().orElse(null);
		}
	}

	static String meta(String description) {
		JsonObject pack = new JsonObject(), root = new JsonObject();
		pack.addProperty("pack_format", SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA));
		pack.addProperty("description", description);
		root.add("pack", pack);
		return EditorFiles.pretty(root) + "\n";
	}

	private static <T> void offThread(MinecraftServer server, Supplier<T> work, Consumer<T> then) {
		Util.ioPool().execute(() -> {
			T result = work.get();
			server.execute(() -> {
				if (server.isRunning()) then.accept(result);
			});
		});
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
		Path folder = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(id.substring(EditorFiles.FOLDER_PACK.length()));
		offThread(server, () -> zip(folder), exported -> reply.accept(exists(server, id) ? exported : gone));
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
		offThread(server, () -> unpack(server, file, zip, unpacked), in -> place(server, in, unpacked, choice, imported -> {
			FileUtils.deleteQuietly(unpacked.toFile());
			importing = false;
			reply.accept(imported);
		}));
	}

	private static Unpacked unpack(MinecraftServer server, String file, byte[] zip, Path unpacked) {
		try {
			PackZip.Content content = PackZip.read(zip);
			String folder = folderFor(content, file);
			boolean later = PackZip.hasRegistries(server, content.files().keySet());
			if (later && server.isDedicatedServer()) throw new PackZip.Refused("ucm.editor.zip.by_hand");
			FileUtils.deleteDirectory(unpacked.toFile());
			PackZip.unpack(content.files(), unpacked);
			if (content.files().keySet().stream().noneMatch(name -> name.matches("data/[^/]+/ucm/.+"))) {
				Files.createDirectories(unpacked.resolve("data").resolve(folder).resolve(Constants.MOD_ID));
			}
			return new Unpacked(folder, later, null);
		} catch (PackZip.Refused e) {
			return new Unpacked("", false, e.getMessage());
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't unpack {}", file, e);
			return new Unpacked("", false, "ucm.editor.zip.write_failed");
		}
	}

	private static String folderFor(PackZip.Content content, String file) throws PackZip.Refused {
		if (content.folder().matches("[\\w-]{1,100}")) return content.folder();
		String folder = folder(content.folder().isEmpty() ? file.replaceFirst("(?i)\\.zip$", "") : content.folder());
		if (folder.isEmpty()) throw new PackZip.Refused("ucm.editor.zip.bad_name");
		return folder;
	}

	private static void place(MinecraftServer server, Unpacked in, Path unpacked, Choice choice, Consumer<Imported> reply) {
		if (in.refused() != null || EditorFiles.saving) {
			reply.accept(Imported.refused("", in.refused() != null ? in.refused() : "ucm.editor.busy"));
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
		EditorFiles.reload(server, List.of(id), () -> {
			List<String> shared = EditorFiles.shared(server, id);
			String message = "ucm.editor.zip.imported" + (shared.isEmpty() ? "" : ".shared") + (in.later() ? ".later" : "");
			reply.accept(new Imported(id, true, message, shared.stream().limit(5).toList(), shared.size()));
		}, () -> {
			try {
				putBack(folder, old, aside);
				reply.accept(Imported.refused("", "ucm.editor.zip.reload_failed"));
			} catch (IOException e) {
				Constants.LOGGER.warn("Couldn't take {} out again", folder, e);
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

	private static void restore(Path copy, Path old) throws IOException {
		try (Stream<Path> all = Files.walk(copy)) {
			for (Path path : all.toList()) {
				Path back = old.resolve(copy.relativize(path));
				if (Files.notExists(back)) Files.copy(path, back, StandardCopyOption.COPY_ATTRIBUTES);
			}
		}
	}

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
