package com.alexander.ucm.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.platform.PlatformHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

public final class PackMirrors {
	public static final String CHANGED = "ucm.editor.mirror.failed.changed";
	// per pack what its files held before the first save that didn't get through
	private static final Map<Path, Map<String, byte[]>> UNCOPIED = new HashMap<>();
	private static CompletableFuture<State> copying = CompletableFuture.completedFuture(null);
	private static boolean own;

	// files are the ones the message is about
	public record State(String pack, boolean ok, String folder, String message, List<String> files) {
	}

	interface Step {
		boolean run(FolderMirror mirror, String file, @Nullable byte[] before) throws IOException, PackJson.Refused;
	}

	public static boolean allowed(ServerPlayer player) {
		return !player.server.isDedicatedServer() && player.server.isSingleplayerOwner(player.getGameProfile());
	}

	// what other players change isn't written to the owner's disk
	static void by(ServerPlayer player) {
		own = allowed(player);
	}

	static void reset() {
		// or it writes old files over new ones once the world is open again
		copying.join();
		own = false;
		UNCOPIED.clear();
		FolderMirror.take();
	}

	public static State state(MinecraftServer server, String pack) {
		try {
			MirrorSettings.Copy copy = settings(server).find(pack);
			return new State(pack, true, copy == null ? "" : copy.folder().toString(), "", List.of());
		} catch (PackJson.Refused e) {
			return refused(pack, e.getMessage());
		} catch (IOException e) {
			return failed(pack, e);
		}
	}

	// an empty folder turns it off
	public static void set(MinecraftServer server, String pack, String typed, boolean overwrite, Consumer<State> reply) {
		if (EditorPacks.importing || EditorFiles.saving) {
			reply.accept(refused(pack, EditorPacks.importing ? "ucm.editor.zip.busy" : "ucm.editor.busy"));
			return;
		}
		if (!EditorPacks.exists(server, pack)) {
			reply.accept(refused(pack, "ucm.editor.zip.pack_gone"));
			return;
		}
		MirrorSettings settings = settings(server);
		Path from = EditorFiles.packDir(server, pack).toAbsolutePath().normalize();
		Path world = server.getWorldPath(LevelResource.ROOT), game = server.getServerDirectory();
		EditorFiles.saving = true;
		copying = EditorPacks.offThread(server, () -> {
			try {
				if (!typed.isBlank()) return copyAll(settings, pack, from, FolderMirror.check(typed, world, game), overwrite);
				settings.store(pack, null);
				return new State(pack, true, "", "ucm.editor.mirror.off", List.of());
			} catch (PackJson.Refused e) {
				return new State(pack, false, typed, e.getMessage(), e.named);
			} catch (IOException e) {
				return failed(pack, e);
			}
		}, new State(pack, false, typed, "ucm.editor.mirror.failed.write", List.of(from.toString())), state -> {
			EditorFiles.saving = false;
			if (state.ok()) UNCOPIED.remove(from);
			reply.accept(state);
		});
	}

	private static State copyAll(MirrorSettings settings, String pack, Path from, Path folder, boolean overwrite) throws IOException, PackJson.Refused {
		MirrorSettings.Copy old = settings.find(pack);
		Map<String, String> copied = old == null || !old.folder().equals(folder) ? new HashMap<>() : new HashMap<>(old.copied());
		FolderMirror mirror = new FolderMirror(from, folder, copied, new HashMap<>());
		List<String> differing = overwrite ? List.of() : mirror.conflicts();
		if (!differing.isEmpty()) return new State(pack, false, folder.toString(), "ucm.editor.mirror.differs", differing);
		mirror.copyAll();
		settings.store(pack, new MirrorSettings.Copy(folder, mirror.copied));
		String message = EditorPacks.overlays(from).isEmpty() ? "ucm.editor.mirror.on" : "ucm.editor.mirror.on.overlays";
		return new State(pack, true, folder.toString(), message, List.of());
	}

	// copies what the last editor action touched, returns what to tell the player
	static List<State> flush(MinecraftServer server) {
		Map<Path, byte[]> kept = FolderMirror.take();
		boolean copies = own;
		own = false;
		Path packs = server.getWorldPath(LevelResource.DATAPACK_DIR).toAbsolutePath().normalize();
		Map<Path, Map<String, byte[]>> changed = new LinkedHashMap<>();
		kept.forEach((file, before) -> {
			if (!file.startsWith(packs)) return;
			Path pack = packs.resolve(packs.relativize(file).getName(0));
			changed.computeIfAbsent(pack, key -> new LinkedHashMap<>()).put(pack.relativize(file).toString().replace('\\', '/'), before);
		});
		List<State> states = new ArrayList<>();
		changed.forEach((pack, files) -> {
			if (copies) states.addAll(copy(settings(server), pack, files, FolderMirror::sync));
			else if (isNew(files)) forget(server, EditorFiles.FOLDER_PACK + pack.getFileName());
		});
		return states;
	}

	// only a pack that was just made gets a new pack.mcmeta
	private static boolean isNew(Map<String, byte[]> files) {
		return files.containsKey("pack.mcmeta") && files.get("pack.mcmeta") == null;
	}

	// the player picked Overwrite it for these
	public static List<State> overwrite(MinecraftServer server, String pack, List<String> files) {
		if (EditorPacks.importing || EditorFiles.saving) return List.of(refused(pack, "ucm.editor.busy"));
		if (!EditorPacks.exists(server, pack)) return List.of(refused(pack, "ucm.editor.zip.pack_gone"));
		Path from = EditorFiles.packDir(server, pack).toAbsolutePath().normalize();
		Map<String, byte[]> picked = new LinkedHashMap<>(UNCOPIED.getOrDefault(from, Map.of()));
		picked.keySet().retainAll(files);
		return copy(settings(server), from, picked, FolderMirror::overwrite);
	}

	static List<State> copy(MirrorSettings settings, Path from, Map<String, byte[]> files, Step step) {
		String pack = EditorFiles.FOLDER_PACK + from.getFileName();
		Map<String, List<String>> failed = new LinkedHashMap<>();
		boolean any = false;
		Map<String, byte[]> uncopied = UNCOPIED.computeIfAbsent(from, key -> new HashMap<>());
		files.forEach((file, before) -> {
			// null is a before too, so no putIfAbsent
			if (!uncopied.containsKey(file)) uncopied.put(file, before);
		});
		try {
			MirrorSettings.Copy copy = settings.find(pack);
			if (copy == null || isNew(files)) {
				UNCOPIED.remove(from);
				// the folder was for an older pack with this name
				if (copy != null) settings.store(pack, null);
				return List.of();
			}
			FolderMirror mirror = new FolderMirror(from, copy.folder(), new HashMap<>(copy.copied()), uncopied);
			for (Map.Entry<String, byte[]> entry : files.entrySet()) {
				String file = entry.getKey();
				try {
					any |= step.run(mirror, file, entry.getValue());
					uncopied.remove(file);
				} catch (PackJson.Refused e) {
					failed.computeIfAbsent(e.getMessage(), key -> new ArrayList<>()).add(file);
				} catch (IOException e) {
					Constants.LOGGER.warn("Couldn't copy {} to {}", from.resolve(file), copy.folder(), e);
					failed.computeIfAbsent("ucm.editor.mirror.failed.write", key -> new ArrayList<>()).add(file);
				}
			}
			if (!mirror.copied.equals(copy.copied())) settings.store(pack, new MirrorSettings.Copy(copy.folder(), mirror.copied));
		} catch (PackJson.Refused e) {
			return List.of(refused(pack, e.getMessage()));
		} catch (IOException e) {
			return List.of(failed(pack, e));
		}
		if (failed.isEmpty()) return any ? List.of(new State(pack, true, "", "ucm.editor.mirror.copied", List.of())) : List.of();
		return failed.entrySet().stream().map(e -> new State(pack, false, "", e.getKey(), e.getValue())).toList();
	}

	// a new pack doesn't take over the folder of an old one with the same name
	static void forget(MinecraftServer server, String pack) {
		try {
			settings(server).store(pack, null);
		} catch (PackJson.Refused | IOException e) {
			Constants.LOGGER.warn("Couldn't forget the folder of {}", pack, e);
		}
	}

	private static State refused(String pack, String message) {
		return new State(pack, false, "", message, List.of());
	}

	private static State failed(String pack, IOException e) {
		Constants.LOGGER.warn("Couldn't copy the pack {} to its folder", pack, e);
		// the message of a file error is its path
		return new State(pack, false, "", "ucm.editor.mirror.failed.write", List.of(String.valueOf(e.getMessage())));
	}

	private static MirrorSettings settings(MinecraftServer server) {
		return new MirrorSettings(PlatformHelper.getInstance().getConfigDir().resolve("ucm-folder-copies.json"), server.getWorldPath(LevelResource.ROOT));
	}

	private PackMirrors() {
	}
}
