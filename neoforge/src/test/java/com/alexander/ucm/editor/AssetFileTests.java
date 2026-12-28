package com.alexander.ucm.editor;

import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AssetFileTests {
	private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

	@BeforeAll
	static void version() {
		SharedConstants.tryDetectVersion();
	}

	private static String path(String id) {
		assertTrue(EditorFiles.isSafe(id, EditorFiles.FOLDERS), id);
		return EditorFiles.target(Path.of("pack"), ResourceLocation.parse(id)).toString().replace('\\', '/');
	}

	@Test
	void assetsSitNextToData() {
		assertEquals("pack/assets/mine/textures/particle/spark.png", path("mine:textures/particle/spark.png"));
		assertEquals("pack/assets/mine/sounds/sword/hit.ogg", path("mine:sounds/sword/hit.ogg"));
		assertEquals("pack/assets/mine/lang/en_us.json", path("mine:lang/en_us"));
		assertEquals("pack/data/mine/ucm/events/hit.json", path("mine:events/hit"));
		for (String bad : List.of("mine:models/item/a.json", "mine:textures/a", "mine:textures/.png", "mine:sounds/a.png", "mine:lang/a/b",
			"mine:lang/../x",
			"mine:textures/../../x.png", "mine:sounds/../lang/x.ogg", "..:textures/a.png")) {
			assertFalse(EditorFiles.isSafe(bad, EditorFiles.FOLDERS), bad);
		}
	}

	@Test
	void soundsRegisterThemselves(@TempDir Path pack) throws IOException {
		ResourceLocation hit = ResourceLocation.parse("mine:sounds/sword/hit.ogg"), byHand = ResourceLocation.parse("mine:sounds/roar.ogg");
		String before = "{\"roar\": {\"subtitle\": \"mine.roar\", \"sounds\": [\"mine:roar\"]}, \"other\": 1.50}";
		Path json = pack.resolve("assets/mine/sounds.json");
		Files.createDirectories(json.getParent());
		Files.writeString(json, before);

		AssetFiles.soundAdded(pack, byHand);
		AssetFiles.soundRemoved(pack, byHand);
		assertEquals(before, Files.readString(json));

		AssetFiles.soundAdded(pack, hit);
		assertEquals(JsonParser.parseString(before.replace("1.50}", "1.50, \"sword.hit\": {\"sounds\": [\"mine:sword/hit\"]}}")),
			JsonParser.parseString(Files.readString(json)));
		AssetFiles.soundRemoved(pack, hit);
		assertEquals(JsonParser.parseString(before), JsonParser.parseString(Files.readString(json)));
	}

	private static byte[] png(int width, int height) {
		return ByteBuffer.allocate(33).put(PNG).putInt(13).put("IHDR".getBytes(StandardCharsets.UTF_8)).putInt(width).putInt(height).array();
	}

	@Test
	void onlyRealPicturesAndSoundsGoUp() {
		assertNull(AssetFiles.refused("textures/a.png", png(16, 4096)));
		assertEquals("ucm.editor.asset.not_png", AssetFiles.refused("textures/a.png", "just some text".getBytes(StandardCharsets.UTF_8)));
		assertEquals("ucm.editor.asset.not_png", AssetFiles.refused("textures/a.png", Arrays.copyOf(png(16, 16), 20)), "cut off");
		assertEquals("ucm.editor.asset.not_png", AssetFiles.refused("textures/a.png", png(0, 0)));
		assertEquals("ucm.editor.asset.png_too_wide", AssetFiles.refused("textures/a.png", png(16, 4097)));
		assertNull(AssetFiles.refused("textures/a.png", Arrays.copyOf(png(16, 16), 1024 * 1024)));
		assertEquals("ucm.editor.asset.png_too_big", AssetFiles.refused("textures/a.png", Arrays.copyOf(png(16, 16), 1024 * 1024 + 1)));
	}

	private static List<String> langErrors(String json) {
		return AssetFiles.checkLang(ResourceLocation.parse("mine:lang/en_us"), JsonParser.parseString(json)).stream().map(LoadError::path).toList();
	}

	@Test
	void langFilesOnlyHaveTexts() {
		assertEquals(List.of(), langErrors("{\"mine.hello\": \"Hello %s\", \"mine.empty\": \"\"}"));
		assertEquals(List.of("mine.count", "mine.more"), langErrors("{\"mine.hello\": \"Hello\", \"mine.count\": 5, \"mine.more\": {\"a\": \"b\"}}"));
	}

	private static void assertFitsBoth(Path pack) {
		PackLocationInfo info = new PackLocationInfo("test", Component.empty(), PackSource.WORLD, Optional.empty());
		for (PackType type : PackType.values()) {
			Pack.Metadata meta = Pack.readPackMetadata(info, new PathPackResources.PathResourcesSupplier(pack),
				SharedConstants.getCurrentVersion().getPackVersion(type));
			assertTrue(meta != null && meta.compatibility().isCompatible(), type.toString());
		}
	}

	@Test
	void packsAreDataAndResources(@TempDir Path pack) throws IOException {
		Path meta = pack.resolve("pack.mcmeta");
		Files.writeString(meta, EditorPacks.meta("Mine", ""));
		assertFitsBoth(pack);

		String before = "{\"pack\": {\"pack_format\": 15, \"description\": {\"text\": \"old\"}}, \"filter\": {\"block\": []}}";
		Files.writeString(meta, before);
		EditorPacks.addFormats(meta);
		assertFitsBoth(pack);
		JsonObject after = JsonParser.parseString(Files.readString(meta)).getAsJsonObject();
		after.getAsJsonObject("pack").remove("supported_formats");
		assertEquals(JsonParser.parseString(before), after);

		String byHand = "{\"pack\": {\"pack_format\": 48, \"supported_formats\": [40, 60], \"description\": \"\"}}";
		Files.writeString(meta, byHand);
		EditorPacks.addFormats(meta);
		assertEquals(byHand, Files.readString(meta));
	}

	@Test
	void zipsHaveTheAssets(@TempDir Path folder) throws IOException, PackZip.Refused {
		Path texture = folder.resolve("assets/mine/textures/a.png");
		Files.createDirectories(texture.getParent());
		Files.write(texture, PNG);
		Files.writeString(folder.resolve("pack.mcmeta"), EditorPacks.meta("Mine", ""));
		Files.writeString(folder.resolve("assets.txt"), "stays here");

		PackZip.Content back = PackZip.read(PackZip.zip(folder));
		assertEquals(Set.of("pack.mcmeta", "assets/mine/textures/a.png"), back.files().keySet());
		assertArrayEquals(PNG, back.files().get("assets/mine/textures/a.png"));
	}
}
