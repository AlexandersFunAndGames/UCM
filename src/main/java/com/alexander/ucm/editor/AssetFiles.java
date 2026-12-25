package com.alexander.ucm.editor;

import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.PngInfo;
import org.apache.commons.lang3.StringUtils;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

public final class AssetFiles {
	public static final int MAX_PNG = 1024 * 1024, MAX_OGG = PackZip.MAX_ZIP;
	private static final int MAX_SIDE = 4096;
	public static final Set<String> FOLDERS = Set.of("textures", "sounds", "lang");
	private static final Pattern PATH = Pattern.compile("textures/.*[^/]\\.png|sounds/.*[^/]\\.ogg|lang/[a-z0-9_]+");
	private static final byte[] OGG = {'O', 'g', 'g', 'S'};

	public static boolean isAsset(String path) {
		return PATH.matcher(path).matches();
	}

	public static boolean isLang(String path) {
		return path.startsWith("lang/") && isAsset(path);
	}

	public static boolean isBinary(String path) {
		return isAsset(path) && !isLang(path);
	}

	@Nullable
	public static String refused(String path, byte[] bytes) {
		if (!isBinary(path)) return "ucm.editor.bad_id";
		boolean png = path.endsWith(".png");
		if (bytes.length > (png ? MAX_PNG : MAX_OGG)) return png ? "ucm.editor.asset.png_too_big" : "ucm.editor.asset.ogg_too_big";
		if (!png) return Arrays.equals(Arrays.copyOf(bytes, OGG.length), OGG) ? null : "ucm.editor.asset.not_ogg";
		PngInfo size;
		try {
			size = PngInfo.fromBytes(bytes);
		} catch (IOException e) {
			return "ucm.editor.asset.not_png";
		}
		if (size.width() < 1 || size.height() < 1) return "ucm.editor.asset.not_png";
		// a texture too big for the atlas fails the whole reload
		return size.width() > MAX_SIDE || size.height() > MAX_SIDE ? "ucm.editor.asset.png_too_wide" : null;
	}

	static List<LoadError> checkLang(ResourceLocation file, JsonElement json) {
		if (!(json instanceof JsonObject texts)) return List.of(new LoadError(file, "", "expected an object like {\"mine.hello\": \"Hello\"}"));
		return texts.entrySet().stream().filter(entry -> !(entry.getValue() instanceof JsonPrimitive p && p.isString()))
			.map(entry -> {
				String value = StringUtils.abbreviate(entry.getValue().toString(), 40);
				return new LoadError(file, entry.getKey(), "'" + entry.getKey() + "' has to be a text, not " + value);
			}).toList();
	}

	static void write(Path pack, ResourceLocation file, Path path, byte[] bytes) throws IOException {
		Path uploaded = path.resolveSibling(path.getFileName() + ".tmp");
		try {
			Files.write(uploaded, bytes);
			soundAdded(pack, file);
			Files.move(uploaded, path, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(uploaded);
		}
	}

	@Nullable
	public static String scriptId(ResourceLocation file) {
		String path = file.getPath();
		if (path.startsWith("sounds/")) return file.getNamespace() + ":" + event(file);
		if (path.startsWith("textures/particle/")) return file.getNamespace() + ":" + path.substring("textures/particle/".length(), path.length() - ".png".length());
		return null;
	}

	private static String event(ResourceLocation sound) {
		return name(sound).replace('/', '.');
	}

	private static String name(ResourceLocation sound) {
		return sound.getPath().substring("sounds/".length(), sound.getPath().length() - ".ogg".length());
	}

	static void soundAdded(Path pack, ResourceLocation file) throws IOException {
		changeSounds(pack, file, sounds -> {
			if (sounds.has(event(file))) return false;
			sounds.add(event(file), entry(file));
			return true;
		});
	}

	static void soundRemoved(Path pack, ResourceLocation file) throws IOException {
		changeSounds(pack, file, sounds -> entry(file).equals(sounds.get(event(file))) && sounds.remove(event(file)) != null);
	}

	// throws on a broken sounds.json before the file is moved or deleted
	static void checkSounds(Path pack, ResourceLocation file) throws IOException {
		changeSounds(pack, file, sounds -> false);
	}

	private static JsonObject entry(ResourceLocation file) {
		JsonArray files = new JsonArray();
		// without the namespace the game looks in minecraft
		files.add(file.getNamespace() + ":" + name(file));
		JsonObject entry = new JsonObject();
		entry.add("sounds", files);
		return entry;
	}

	private static void changeSounds(Path pack, ResourceLocation file, Predicate<JsonObject> change) throws IOException {
		if (!file.getPath().startsWith("sounds/")) return;
		Path json = pack.resolve("assets").resolve(file.getNamespace()).resolve("sounds.json"), written = json.resolveSibling("sounds.json.tmp");
		JsonObject sounds = Files.exists(json) ? GsonHelper.parse(Files.readString(json)) : new JsonObject();
		if (!change.test(sounds)) return;
		try {
			Files.writeString(written, EditorFiles.pretty(sounds) + "\n");
			Files.move(written, json, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(written);
		}
	}

	private AssetFiles() {
	}
}
