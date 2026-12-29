package com.alexander.ucm.editor;

import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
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
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
	void overlayFilesAreWritten(@TempDir Path pack) throws IOException {
		put(pack.resolve("pack.mcmeta"), "{\"pack\": {\"pack_format\": 48, \"description\": \"\"}, \"overlays\": {\"entries\": ["
			+ "{\"formats\": 48, \"directory\": \"new\"}, {\"formats\": 34, \"directory\": \"client\"}]}}");
		ResourceLocation script = ResourceLocation.parse("mine:events/hit"), texture = ResourceLocation.parse("mine:textures/a.png");
		Path base = pack.resolve("data/mine/ucm/events/hit.json");
		put(base, "{}");
		put(pack.resolve("client/data/mine/ucm/events/hit.json"), "{}");
		assertEquals(base, EditorFiles.target(pack, script), "overlay for another version");
		Path data = put(pack.resolve("new/data/mine/ucm/events/hit.json"), "{}");
		assertEquals(data, EditorFiles.target(pack, script));
		put(pack.resolve("new/assets/mine/textures/a.png"), "");
		Path asset = put(pack.resolve("client/assets/mine/textures/a.png"), "");
		assertEquals(asset, EditorFiles.target(pack, texture), "assets use the resource format");
	}

	private static JsonElement json(Path file) throws IOException {
		return JsonParser.parseString(Files.readString(file));
	}

	private static Path put(Path file, String text) throws IOException {
		Files.createDirectories(file.getParent());
		return Files.writeString(file, text);
	}

	private static ResourceLocation sound(String name) {
		return ResourceLocation.parse("mine:sounds/" + name + ".ogg");
	}

	@Test
	void soundsRegisterThemselves(@TempDir Path pack) throws IOException, SoundEvents.Refused {
		String before = "{\"roar\": {\"subtitle\": \"mine.roar\", \"replace\": true, \"sounds\": [\"mine:roar\"]},"
			+ " \"many\": {\"sounds\": [{\"name\": \"mine:roar\", \"volume\": 0.5}, \"roar\", {\"name\": \"mine:roar\", \"type\": \"event\"}]}}";
		Path json = put(pack.resolve("assets/mine/sounds.json"), before), lang = put(pack.resolve("assets/mine/lang/en_us.json"), "{\"mine.roar\": \"Roar\"}");

		SoundEvents events = new SoundEvents(pack);
		events.added(sound("roar"), "", "");
		events.save();
		assertEquals(before, Files.readString(json));

		events.added(sound("sword/hit"), "Hit", "");
		events.added(sound("sword/swing"), "Swoosh", "sword.hit");
		events.save();
		assertEquals(JsonParser.parseString("{\"subtitle\": \"subtitles.mine.sword.hit\", \"sounds\": [\"mine:sword/hit\", \"mine:sword/swing\"]}"),
			json(json).getAsJsonObject().get("sword.hit"));
		assertFalse(json(json).getAsJsonObject().has("sword.swing"));
		assertEquals(JsonParser.parseString("{\"mine.roar\": \"Roar\", \"subtitles.mine.sword.hit\": \"Swoosh\"}"), json(lang));

		events.renamed(sound("sword/hit"), sound("blade"));
		events.renamed(sound("roar"), sound("growl"));
		events.save();
		assertEquals(JsonParser.parseString("{\"many\": {\"sounds\": [{\"name\": \"mine:growl\", \"volume\": 0.5}, \"roar\","
			+ " {\"name\": \"mine:growl\", \"type\": \"event\"}]},"
			+ " \"blade\": {\"subtitle\": \"subtitles.mine.blade\", \"sounds\": [\"mine:blade\", \"mine:sword/swing\"]},"
			+ " \"growl\": {\"subtitle\": \"mine.roar\", \"replace\": true, \"sounds\": [\"mine:growl\"]}}"), json(json));
		assertEquals(JsonParser.parseString("{\"mine.roar\": \"Roar\", \"subtitles.mine.blade\": \"Swoosh\"}"), json(lang));
		assertEquals("ucm.editor.asset.event_exists", assertThrows(SoundEvents.Refused.class, () -> events.renamed(sound("blade"), sound("many"))).getMessage());

		SoundEvents later = new SoundEvents(pack);
		for (String gone : List.of("growl", "blade", "sword/swing")) later.removed(sound(gone));
		later.save();
		assertEquals(Set.of("many"), json(json).getAsJsonObject().keySet());
		assertEquals(JsonParser.parseString("{\"mine.roar\": \"Roar\"}"), json(lang));
	}

	@Test
	void soundEventsCanBeChanged(@TempDir Path pack) throws IOException, SoundEvents.Refused {
		Path json = put(pack.resolve("assets/mine/sounds.json"), "{\"hit\": {\"sounds\": [\"mine:hit\"]},"
			+ " \"all\": {\"subtitle\": \"mine.all\", \"sounds\": [{\"name\": \"mine:a\", \"weight\": 2}, \"mine:hit\"]}}");
		put(pack.resolve("assets/mine/sounds/b.ogg"), "OggS");

		SoundEvents events = new SoundEvents(pack);
		assertEquals(new SoundEvents.Info("mine:sounds/hit.ogg", "", "hit", "", List.of("mine:hit"), Map.of("hit", "", "all", "")), events.info(sound("hit")));
		assertEquals("all", events.info(sound("a")).event());
		events.changed(sound("a"), "all", "", List.of("mine:a", "mine:b"));
		events.save();
		assertEquals(JsonParser.parseString("{\"subtitle\": \"mine.all\", \"sounds\": [{\"name\": \"mine:a\", \"weight\": 2}, \"mine:b\"]}"),
			json(json).getAsJsonObject().get("all"));
		events.changed(sound("a"), "all", "Everything", List.of("mine:b"));
		events.save();
		assertEquals("Everything", json(pack.resolve("assets/mine/lang/en_us.json")).getAsJsonObject().get("mine.all").getAsString());
		events.changed(sound("a"), "all", "", List.of("mine:b"));
		assertEquals("", new SoundEvents(pack).info(sound("a")).event());
		events.save();
		assertFalse(json(json).getAsJsonObject().getAsJsonObject("all").has("subtitle"));

		for (List<String> bad : List.of(List.<String>of(), List.of("mine:missing"), List.of("mine:../sounds/b"), List.of("..:b"), List.of("b"))) {
			assertThrows(SoundEvents.Refused.class, () -> new SoundEvents(pack).changed(sound("a"), "all", "", bad), bad.toString());
		}
		assertThrows(SoundEvents.Refused.class, () -> new SoundEvents(pack).changed(sound("a"), "none", "", List.of("mine:b")));
		assertThrows(SoundEvents.Refused.class, () -> new SoundEvents(pack).added(sound("c"), "", "none"));
	}

	@Test
	void sharedSubtitleTextsStay(@TempDir Path pack) throws IOException, SoundEvents.Refused {
		String shared = "{\"a\": {\"subtitle\": \"subtitles.mine.a\", \"sounds\": [\"mine:a\"]},"
			+ " \"b\": {\"subtitle\": \"subtitles.mine.a\", \"sounds\": [\"mine:b\"]},"
			+ " \"c\": {\"subtitle\": \"subtitles.mine.c\", \"sounds\": [\"mine:c\"]}}";
		String texts = "{\"subtitles.mine.a\": \"Shared\"}";
		Path json = put(pack.resolve("assets/mine/sounds.json"), shared), lang = put(pack.resolve("assets/mine/lang/en_us.json"), texts);

		SoundEvents events = new SoundEvents(pack);
		events.changed(sound("a"), "a", "", List.of("mine:a"));
		events.save();
		assertEquals(JsonParser.parseString(texts), json(lang));
		put(json, shared);
		SoundEvents deleted = new SoundEvents(pack);
		deleted.removed(sound("a"));
		deleted.save();
		assertEquals(JsonParser.parseString(texts), json(lang));

		put(json, shared);
		SoundEvents renamed = new SoundEvents(pack);
		renamed.renamed(sound("a"), sound("d"));
		renamed.renamed(sound("c"), sound("e"));
		renamed.save();
		assertEquals(JsonParser.parseString(texts), json(lang));
		assertEquals("subtitles.mine.a", json(json).getAsJsonObject().getAsJsonObject("d").get("subtitle").getAsString());
		assertEquals("subtitles.mine.c", json(json).getAsJsonObject().getAsJsonObject("e").get("subtitle").getAsString(), "no text to move");
	}

	@Test
	void soundEventEntriesAreNotFiles(@TempDir Path pack) throws IOException, SoundEvents.Refused {
		String ref = "{\"name\": \"mine:hit\", \"type\": \"event\"}";
		Path json = put(pack.resolve("assets/mine/sounds.json"), "{\"hit\": {\"sounds\": [\"mine:other\"]},"
			+ " \"mix\": {\"sounds\": [" + ref + ", \"mine:b\"]}}");
		put(pack.resolve("assets/mine/sounds/hit.ogg"), "OggS");

		SoundEvents events = new SoundEvents(pack);
		assertEquals(List.of("mine:b"), events.info(sound("b")).sounds());
		events.changed(sound("b"), "mix", "", List.of("mine:b", "mine:hit"));
		events.save();
		assertEquals(JsonParser.parseString("[" + ref + ", \"mine:b\", \"mine:hit\"]"),
			json(json).getAsJsonObject().getAsJsonObject("mix").get("sounds"));
		events.changed(sound("b"), "mix", "", List.of());
		events.renamed(sound("hit"), sound("hop"));
		events.save();
		assertEquals(JsonParser.parseString("{\"hit\": {\"sounds\": [\"mine:other\"]}, \"mix\": {\"sounds\": [" + ref + "]},"
			+ " \"hop\": {\"sounds\": [\"mine:hop\"]}}"), json(json));
	}

	@Test
	void brokenSoundFilesStayAsTheyAre(@TempDir Path pack) throws IOException {
		Path json = pack.resolve("assets/mine/sounds.json"), lang = pack.resolve("assets/mine/lang/en_us.json");
		String fine = "{\"hit\": {\"subtitle\": \"subtitles.mine.hit\", \"sounds\": [\"mine:hit\"]}}";
		List<List<String>> broken = List.of(List.of("{", "{}"), List.of("[]", "{}"), List.of("{\"a\": 1}", "{}"), List.of("{\"a\": {}}", "{}"),
			List.of("{\"a\": {\"sounds\": \"mine:a\"}}", "{}"), List.of("{\"a\": {\"sounds\": [{}]}}", "{}"), List.of(fine, "[]"), List.of(fine, "{"),
			List.of("{\"Sword Hit\": {\"sounds\": []}}", "{}"));
		for (List<String> files : broken) {
			put(json, files.get(0));
			put(lang, files.get(1));
			assertThrows(SoundEvents.Refused.class, () -> new SoundEvents(pack).added(sound("new"), "New", ""), files.toString());
			assertThrows(SoundEvents.Refused.class, () -> new SoundEvents(pack).removed(sound("hit")), files.toString());
			assertThrows(SoundEvents.Refused.class, () -> new SoundEvents(pack).renamed(sound("hit"), sound("new")), files.toString());
			assertEquals(files, List.of(Files.readString(json), Files.readString(lang)));
		}
	}

	@Test
	void sharedSubtitlesStay(@TempDir Path pack) throws Exception {
		Path json = pack.resolve("assets/mine/sounds.json"), lang = pack.resolve("assets/mine/lang/en_us.json");
		Files.createDirectories(lang.getParent());
		Files.writeString(json, """
			{"b": {"subtitle": "subtitles.mine.a", "sounds": ["mine:b"]}, "c": {"subtitle": "subtitles.mine.c", "sounds": ["mine:c"]}}""");
		Files.writeString(lang, """
			{"subtitles.mine.a": "Roars", "subtitles.mine.c": "Bites"}""");
		SoundEvents renamed = new SoundEvents(pack);
		renamed.renamed(ResourceLocation.parse("mine:sounds/c.ogg"), ResourceLocation.parse("mine:sounds/a.ogg"));
		assertEquals("Bites", renamed.info(ResourceLocation.parse("mine:sounds/a.ogg")).subtitle());
		assertEquals("Roars", renamed.info(ResourceLocation.parse("mine:sounds/b.ogg")).subtitle());

		SoundEvents added = new SoundEvents(pack);
		added.added(ResourceLocation.parse("mine:sounds/a.ogg"), "Howls", "");
		assertEquals("Howls", added.info(ResourceLocation.parse("mine:sounds/a.ogg")).subtitle());
		assertEquals("Roars", added.info(ResourceLocation.parse("mine:sounds/b.ogg")).subtitle());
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
