package com.alexander.ucm.editor;

import com.alexander.ucm.Constants;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.GsonHelper;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

// death.attack texts of a damage type, in the en_us of its pack
public final class DeathMessages extends PackJson {
	public static final int MAX_TEXT = 1024;

	public record Info(String id, String message, String text) {
		public static Info failed(String id, String message) {
			return new Info(id, message, "");
		}
	}

	DeathMessages(Path pack) {
		super(pack);
	}

	static boolean isDamageType(String id) {
		return EditorFiles.isSafe(id, Set.of("damage_type"));
	}

	public static Info info(MinecraftServer server, String open, String id) {
		if (!isDamageType(id)) return Info.failed(id, "ucm.editor.bad_id");
		if (!open.equals(EditorFiles.PACK) && !EditorPacks.exists(server, open)) return Info.failed(id, "ucm.editor.pack.gone");
		try {
			return new Info(id, "", new DeathMessages(EditorFiles.packDir(server, open)).text(ResourceLocation.parse(id)));
		} catch (Refused e) {
			return Info.failed(id, e.getMessage());
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't read the death message of {}", id, e);
			return Info.failed(id, "ucm.editor.asset.unreadable");
		}
	}

	String text(ResourceLocation file) throws IOException, Refused {
		String key = key(EditorFiles.target(pack, file));
		String text = texts(file.getNamespace()).get(key) instanceof JsonPrimitive p ? p.getAsString() : "";
		if (text.length() > MAX_TEXT) throw new Refused("ucm.editor.damage_type.death.too_long");
		return text;
	}

	// an empty text takes the message out again
	void change(ResourceLocation file, String text) throws IOException, Refused {
		Path type = EditorFiles.target(pack, file);
		String key = key(type);
		JsonObject texts = texts(file.getNamespace());
		JsonElement old = texts.get(key);
		String other = shared(file, key);
		if (other != null && !text.equals(old instanceof JsonPrimitive p ? p.getAsString() : "")) {
			throw new Refused("ucm.editor.damage_type.death.shared", List.of(other));
		}
		for (String suffix : List.of("", ".player", ".item")) {
			JsonElement current = texts.get(key + suffix);
			// a different text there was written by hand
			if (!suffix.isEmpty() && current != null && !current.equals(old)) continue;
			if (text.isEmpty()) texts.remove(key + suffix);
			else texts.addProperty(key + suffix, text);
		}
	}

	private String key(Path type) throws IOException, Refused {
		if (!Files.isRegularFile(type)) throw new Refused("ucm.editor.damage_type.death.save_first");
		String key = messageKey(type);
		if (key.isEmpty()) throw new Refused("ucm.editor.damage_type.death.bad_file");
		return key;
	}

	private static String messageKey(Path type) throws IOException {
		try {
			JsonObject root = GsonHelper.parse(Files.readString(type));
			JsonObject damage = root.get("neoforge:value") instanceof JsonObject value ? value : root;
			return damage.get("message_id") instanceof JsonPrimitive p ? "death.attack." + p.getAsString() : "";
		} catch (JsonParseException e) {
			return "";
		}
	}

	// the id of another damage type with the same message
	@Nullable
	private String shared(ResourceLocation file, String key) throws IOException {
		// the world folder has a ./ in it
		Path data = pack.resolve("data").normalize();
		if (!Files.isDirectory(data)) return null;
		List<Path> others;
		try (Stream<Path> paths = Files.walk(data)) {
			others = paths.filter(path -> path.toString().endsWith(".json") && Files.isRegularFile(path))
				.filter(path -> data.relativize(path).getNameCount() > 2 && data.relativize(path).getName(1).toString().equals("damage_type"))
				.toList();
		}
		for (Path other : others) {
			if (!messageKey(other).equals(key)) continue;
			Path inside = data.relativize(other);
			String name = inside.subpath(2, inside.getNameCount()).toString().replace(File.separatorChar, '/');
			String id = inside.getName(0) + ":" + name.substring(0, name.length() - ".json".length());
			// an overlay copy has the same id
			if (!id.equals(file.getNamespace() + ":" + file.getPath().substring(DamageFiles.TYPES.length()))) return id;
		}
		return null;
	}

	private JsonObject texts(String namespace) throws IOException, Refused {
		return load(pack.resolve("assets").resolve(namespace).resolve("lang/en_us.json"), "ucm.editor.damage_type.death.bad_texts");
	}
}
