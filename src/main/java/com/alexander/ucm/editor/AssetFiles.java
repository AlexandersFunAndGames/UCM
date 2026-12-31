package com.alexander.ucm.editor;

import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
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

	static void write(Path path, byte[] bytes, SoundEvents sounds) throws IOException {
		Path uploaded = path.resolveSibling(path.getFileName() + ".tmp");
		FolderMirror.keep(path);
		try {
			Files.write(uploaded, bytes);
			sounds.save();
			Files.move(uploaded, path, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(uploaded);
		}
	}

	@Nullable
	public static String scriptId(ResourceLocation file) {
		String path = file.getPath();
		if (path.startsWith("sounds/")) return file.getNamespace() + ":" + SoundEvents.event(file);
		for (String folder : List.of("textures/particle/", "textures/screen/", "textures/auras/", "textures/overlays/", "textures/decals/")) {
			if (path.startsWith(folder)) return file.getNamespace() + ":" + path.substring(folder.length(), path.length() - ".png".length());
		}
		return null;
	}

	static String name(ResourceLocation sound) {
		return sound.getPath().substring("sounds/".length(), sound.getPath().length() - ".ogg".length());
	}

	private AssetFiles() {
	}
}
