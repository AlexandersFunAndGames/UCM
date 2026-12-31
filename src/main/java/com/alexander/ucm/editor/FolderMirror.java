package com.alexander.ucm.editor;

import com.google.common.collect.Sets;
import com.google.common.hash.Hashing;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;

// copies a pack's data and assets into a folder outside the world
final class FolderMirror {
	private static final Pattern MIRRORED = Pattern.compile("(data|assets)/[a-z0-9_.-]+/[a-z0-9_./-]+(?<!\\.tmp)");
	private static final Pattern MERGED = Pattern.compile("assets/[^/]+/(lang/[^/]+|sounds)\\.json");
	private static final TypeAdapter<JsonObject> STRICT = new Gson().getAdapter(JsonObject.class);
	// what the pack files held before the editor touched them, null when they didn't exist
	private static final Map<Path, byte[]> BEFORE = new LinkedHashMap<>();

	private final Path pack, target;
	// hashes of what the last copy wrote, a file that still has its hash wasn't changed by hand
	final Map<String, String> copied;
	// the oldest before of each file that didn't get through yet
	private final Map<String, byte[]> uncopied;

	FolderMirror(Path pack, Path target, Map<String, String> copied, Map<String, byte[]> uncopied) {
		this.pack = pack;
		this.target = target;
		this.copied = copied;
		this.uncopied = uncopied;
	}

	static void keep(Path... files) throws IOException {
		for (Path file : files) {
			Path path = file.toAbsolutePath().normalize();
			if (!BEFORE.containsKey(path)) BEFORE.put(path, read(path));
		}
	}

	static Map<Path, byte[]> take() {
		Map<Path, byte[]> kept = new LinkedHashMap<>(BEFORE);
		BEFORE.clear();
		return kept;
	}

	static Path check(String typed, Path world, Path game) throws IOException, PackJson.Refused {
		Path folder;
		try {
			folder = Path.of(typed.strip());
		} catch (InvalidPathException e) {
			throw new PackJson.Refused("ucm.editor.mirror.relative");
		}
		if (!folder.isAbsolute()) throw new PackJson.Refused("ucm.editor.mirror.relative");
		if (!Files.isDirectory(folder)) throw new PackJson.Refused("ucm.editor.mirror.missing");
		Path project = folder.resolve("src/main/resources"), mods = game.resolve("mods"), inside = world.toRealPath();
		Path real = (Files.isDirectory(project) ? project : folder).toRealPath();
		if (real.startsWith(inside)) throw new PackJson.Refused("ucm.editor.mirror.world");
		if (inside.startsWith(real) || game.toRealPath().startsWith(real)) throw new PackJson.Refused("ucm.editor.mirror.parent");
		if (Files.isDirectory(mods) && real.startsWith(mods.toRealPath())) throw new PackJson.Refused("ucm.editor.mirror.mods");
		return real;
	}

	// files there that copying everything would overwrite
	List<String> conflicts() throws IOException, PackJson.Refused {
		List<String> conflicts = new ArrayList<>();
		for (String file : files()) {
			byte[] now = read(pack.resolve(file)), there = read(spot(file));
			if (there == null || same(file, now, there)) continue;
			if (MERGED.matcher(file).matches()) {
				JsonObject theirs = json(file, there);
				if (json(file, now).entrySet().stream().anyMatch(e -> theirs.has(e.getKey()) && !theirs.get(e.getKey()).equals(e.getValue()))) conflicts.add(file);
			} else if (!isLastCopy(file, there)) conflicts.add(file);
		}
		return conflicts;
	}

	void copyAll() throws IOException, PackJson.Refused {
		for (String file : files()) overwrite(file, null);
	}

	// one file the editor saved or removed, false when it isn't one we copy
	boolean sync(String file, @Nullable byte[] before) throws IOException, PackJson.Refused {
		if (!mirrored(file)) {
			// pack.mcmeta and pack.png belong to the pack, folders next to data and assets are overlays
			if (file.contains("/")) throw new PackJson.Refused("ucm.editor.mirror.failed.overlay");
			return false;
		}
		byte[] now = read(pack.resolve(file)), there = read(spot(file));
		if (there != null && MERGED.matcher(file).matches()) {
			syncKeys(file, now, before, there);
			return true;
		}
		if (there != null && !same(file, now, there) && !same(file, before, there) && !isLastCopy(file, there)) throw changed(now);
		return overwrite(file, before);
	}

	private static PackJson.Refused changed(@Nullable byte[] now) {
		return new PackJson.Refused(now == null ? "ucm.editor.mirror.failed.left" : PackMirrors.CHANGED);
	}

	// keys that were changed there stay, the others still get copied
	private void syncKeys(String file, @Nullable byte[] now, @Nullable byte[] before, byte[] there) throws IOException, PackJson.Refused {
		JsonObject last = old(file, before), old = old(file, uncopied.getOrDefault(file, before)), theirs = json(file, there), left = json(file, now);
		Map<String, JsonElement> changes = changes(old, left);
		List<String> kept = changes.keySet().stream().filter(key -> {
			JsonElement value = theirs.get(key);
			return value != null && !value.equals(changes.get(key)) && !value.equals(old.get(key)) && !value.equals(last.get(key));
		}).toList();
		changes.keySet().removeAll(kept);
		merge(file, spot(file), there, now, changes);
		if (kept.isEmpty()) return;
		for (String key : kept) {
			if (old.has(key)) left.add(key, old.get(key));
			else left.remove(key);
		}
		uncopied.put(file, left.toString().getBytes(StandardCharsets.UTF_8));
		throw changed(now);
	}

	// the pack wins, in lang files and sounds.json only on the keys that changed since before
	boolean overwrite(String file, @Nullable byte[] before) throws IOException, PackJson.Refused {
		Path spot = spot(file);
		byte[] now = read(pack.resolve(file)), there = read(spot);
		if (MERGED.matcher(file).matches() && there != null) {
			merge(file, spot, there, now, changes(old(file, uncopied.getOrDefault(file, before)), json(file, now)));
			return true;
		}
		if (now == null) {
			Files.deleteIfExists(spot);
			copied.remove(file);
			return true;
		}
		if (there == null || !same(file, now, there)) put(spot, now);
		copied.put(file, hash(file, now));
		return true;
	}

	private static Map<String, JsonElement> changes(JsonObject before, JsonObject now) {
		Map<String, JsonElement> changes = new LinkedHashMap<>();
		for (String key : Sets.union(before.keySet(), now.keySet())) {
			if (!Objects.equals(before.get(key), now.get(key))) changes.put(key, now.get(key));
		}
		return changes;
	}

	private static void merge(String file, Path spot, byte[] there, @Nullable byte[] now, Map<String, JsonElement> changes)
		throws IOException, PackJson.Refused {
		JsonObject theirs = json(file, there), merged = theirs.deepCopy();
		changes.forEach((key, value) -> {
			if (value == null) merged.remove(key);
			else merged.add(key, value);
		});
		if (merged.equals(theirs)) return;
		if (now == null && merged.isEmpty()) {
			Files.delete(spot);
			return;
		}
		changes.keySet().removeIf(key -> Objects.equals(merged.get(key), theirs.get(key)));
		byte[] text = JsonText.edit(new String(there, StandardCharsets.UTF_8), changes).getBytes(StandardCharsets.UTF_8);
		// a key that's in there twice can come out wrong
		if (!json(file, text).equals(merged)) throw new PackJson.Refused("ucm.editor.mirror.failed.json", List.of(file));
		put(spot, text);
	}

	private List<String> files() throws IOException {
		List<String> files = new ArrayList<>();
		for (String folder : List.of("data", "assets")) {
			if (!Files.isDirectory(pack.resolve(folder))) continue;
			try (Stream<Path> all = Files.walk(pack.resolve(folder))) {
				all.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
					.map(path -> pack.relativize(path).toString().replace('\\', '/'))
					.filter(FolderMirror::mirrored)
					.forEach(files::add);
			} catch (UncheckedIOException e) {
				throw e.getCause();
			}
		}
		return files;
	}

	private static boolean mirrored(String file) {
		return MIRRORED.matcher(file).matches() && Stream.of(file.split("/", -1)).noneMatch(part -> part.isEmpty() || part.equals(".") || part.equals(".."));
	}

	// where the file goes, never through a link that leaves the folder
	private Path spot(String file) throws IOException, PackJson.Refused {
		if (!Files.isDirectory(target)) throw new PackJson.Refused("ucm.editor.mirror.failed.gone");
		Path spot = target.resolve(file), existing = spot;
		while (!Files.exists(existing, LinkOption.NOFOLLOW_LINKS)) existing = existing.getParent();
		if (Files.isSymbolicLink(spot) || !existing.toRealPath().startsWith(target.toRealPath())) {
			throw new PackJson.Refused("ucm.editor.mirror.failed.link", List.of(file));
		}
		return spot;
	}

	private static void put(Path spot, byte[] bytes) throws IOException {
		Files.createDirectories(spot.getParent());
		Path temp = spot.resolveSibling("ucm-" + UUID.randomUUID() + ".tmp");
		try {
			Files.write(temp, bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
			Files.move(temp, spot, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(temp);
		}
	}

	@Nullable
	private static byte[] read(Path path) throws IOException {
		return Files.isRegularFile(path) ? Files.readAllBytes(path) : null;
	}

	private boolean isLastCopy(String file, byte[] there) {
		return hash(file, there).equals(copied.get(file));
	}

	private static boolean same(String file, @Nullable byte[] a, @Nullable byte[] b) {
		return a == null || b == null ? a == b : plain(file, a).equals(plain(file, b));
	}

	private static String hash(String file, byte[] bytes) {
		return Hashing.sha256().hashString(plain(file, bytes), StandardCharsets.UTF_8).toString();
	}

	// what's left when json formatting and git's line endings don't count
	private static String plain(String file, byte[] bytes) {
		String text = new String(bytes, StandardCharsets.ISO_8859_1);
		if (file.endsWith(".json")) {
			try {
				return json(file, bytes).toString();
			} catch (PackJson.Refused e) {
				return text.replace("\r\n", "\n");
			}
		}
		// git takes files with a zero in them as binary too
		return text.indexOf(0) < 0 ? text.replace("\r\n", "\n") : text;
	}

	// without a readable before every key counts as changed, the ones that differ there get asked about
	private static JsonObject old(String file, @Nullable byte[] before) {
		try {
			return json(file, before);
		} catch (PackJson.Refused e) {
			return new JsonObject();
		}
	}

	private static JsonObject json(String file, @Nullable byte[] bytes) throws PackJson.Refused {
		if (bytes == null) return new JsonObject();
		try {
			JsonReader reader = new JsonReader(new StringReader(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()));
			JsonObject json = STRICT.read(reader);
			// throws for a comment after the last bracket, it would get lost in a rewrite
			if (reader.peek() != JsonToken.END_DOCUMENT) throw new JsonParseException("Text after the end");
			return json;
		} catch (JsonParseException | IOException e) {
			throw new PackJson.Refused("ucm.editor.mirror.failed.json", List.of(file));
		}
	}
}
