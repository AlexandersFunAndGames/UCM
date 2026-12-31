package com.alexander.ucm.editor;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.util.GsonHelper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// json files of one pack, nothing is written before save()
class PackJson {
	final Path pack;
	private final Map<Path, JsonObject> files = new LinkedHashMap<>(), disk = new HashMap<>();

	static class Refused extends Exception {
		final List<String> named;

		Refused(String message) {
			this(message, List.of());
		}

		Refused(String message, List<String> named) {
			super(message);
			this.named = named;
		}
	}

	interface Step {
		void run() throws IOException;
	}

	PackJson(Path pack) {
		this.pack = pack;
	}

	JsonObject load(Path path, String refused) throws IOException, Refused {
		JsonObject json = files.get(path);
		if (json != null) return json;
		try {
			json = Files.exists(path) ? GsonHelper.parse(Files.readString(path)) : new JsonObject();
		} catch (JsonParseException e) {
			throw new Refused(refused);
		}
		files.put(path, json);
		disk.put(path, json.deepCopy());
		return json;
	}

	void save() throws IOException {
		save(() -> {}, () -> {});
	}

	// the asset is only touched once the new files are written, undo runs when they can't be swapped in
	void save(Step asset, Step undo) throws IOException {
		List<Path> changed = new ArrayList<>();
		try {
			for (Map.Entry<Path, JsonObject> file : files.entrySet()) {
				Path path = file.getKey();
				if (file.getValue().equals(disk.get(path))) continue;
				Files.createDirectories(path.getParent());
				FolderMirror.keep(path);
				Files.writeString(temp(path), EditorFiles.pretty(file.getValue()) + "\n");
				changed.add(path);
			}
			asset.run();
			try {
				for (Path path : changed) Files.move(temp(path), path, StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException e) {
				undo.run();
				throw e;
			}
		} finally {
			for (Path path : files.keySet()) Files.deleteIfExists(temp(path));
		}
	}

	// swapped in, so a failed write keeps the old file
	static void replace(Path path, String text) throws IOException {
		FolderMirror.keep(path);
		try {
			Files.writeString(temp(path), text);
			Files.move(temp(path), path, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(temp(path));
		}
	}

	private static Path temp(Path path) {
		return path.resolveSibling(path.getFileName() + ".tmp");
	}
}
