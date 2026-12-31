package com.alexander.ucm.editor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MirrorSettingsTests {
	private static final String LANG = "assets/a/lang/en_us.json";

	@TempDir
	Path temp;
	private Path file, world;
	private MirrorSettings settings;

	@BeforeEach
	void folders() throws IOException {
		file = temp.resolve("config/copies.json");
		Files.createDirectories(file.getParent());
		world = Files.createDirectories(temp.resolve("saves/world"));
		settings = new MirrorSettings(file, world);
	}

	@Test
	void aRemadeWorldStartsWithoutFolders() throws IOException, PackJson.Refused {
		MirrorSettings.Copy copy = new MirrorSettings.Copy(temp.resolve("mod"), Map.of("data/a/x.json", "hash"));
		settings.store("file/ucm", copy);
		assertEquals(copy, settings.find("file/ucm"));

		Files.move(world, temp.resolve("old"));
		Files.createDirectories(world);
		assertNull(settings.find("file/ucm"));
		settings.store("file/other", copy);
		assertNull(settings.find("file/ucm"));
		assertEquals(copy, settings.find("file/other"));
	}

	@Test
	void movesABrokenConfigAside() throws IOException, PackJson.Refused {
		settings.store("file/ucm", new MirrorSettings.Copy(temp.resolve("mod"), Map.of()));
		String good = Files.readString(file);
		for (String broken : new String[] {"not json", "[]", good.replaceFirst("\"packs\": ", "\"packs\": 3, \"was\": "), good.replace("mod\"", "\\u0000\"")}) {
			Files.writeString(file, broken);
			assertThrows(PackJson.Refused.class, () -> settings.find("file/ucm"), broken);
			assertFalse(Files.exists(file));
			assertEquals(broken, Files.readString(temp.resolve("config/copies.json.broken")));
			assertNull(settings.find("file/ucm"));
		}
	}

	@Test
	void saysWhatWasCopied() throws IOException, PackJson.Refused {
		String hit = "data/a/x.json", overlay = "new/data/a/y.json";
		Path pack = Files.createDirectories(world.resolve("datapacks/ucm")), mod = Files.createDirectories(temp.resolve("mod"));
		Files.createDirectories(pack.resolve("data/a"));
		Files.writeString(pack.resolve(hit), "1");
		Map<String, byte[]> saved = new HashMap<>();
		saved.put(hit, null);
		assertEquals(List.of(), PackMirrors.copy(settings, pack, saved, FolderMirror::sync));
		settings.store("file/ucm", new MirrorSettings.Copy(mod, Map.of()));
		assertEquals(List.of("ucm.editor.mirror.copied"), messages(PackMirrors.copy(settings, pack, saved, FolderMirror::sync)));
		assertEquals("1", Files.readString(mod.resolve(hit)));

		saved.put(overlay, null);
		assertEquals(List.of(new PackMirrors.State("file/ucm", false, "", "ucm.editor.mirror.failed.overlay", List.of(overlay))),
			PackMirrors.copy(settings, pack, saved, FolderMirror::sync));
		Files.writeString(mod.resolve(hit), "by hand");
		Files.writeString(pack.resolve(hit), "2");
		saved.remove(overlay);
		assertEquals(List.of(PackMirrors.CHANGED), messages(PackMirrors.copy(settings, pack, saved, FolderMirror::sync)));

		// deleted by hand and made again by a save
		saved.put("pack.mcmeta", null);
		assertEquals(List.of(), PackMirrors.copy(settings, pack, saved, FolderMirror::sync));
		assertNull(settings.find("file/ucm"));
		assertEquals("by hand", Files.readString(mod.resolve(hit)));
	}

	@Test
	void aKeyThatFailedGoesAlongWithTheNextSave() throws IOException, PackJson.Refused {
		Path pack = Files.createDirectories(world.resolve("datapacks/ucm")), mod = langFolder("{ broken");
		assertEquals(List.of("ucm.editor.mirror.failed.json"), save(pack, "{\"k\": \"1\"}", "{\"k\": \"1\", \"a\": \"1\"}"));
		Files.writeString(mod.resolve(LANG), "{\"k\": \"1\"}");
		assertEquals(List.of("ucm.editor.mirror.copied"),
			save(pack, "{\"k\": \"1\", \"a\": \"1\"}", "{\"k\": \"1\", \"a\": \"1\", \"b\": \"1\"}"));
		assertEquals("{\"k\": \"1\", \"a\": \"1\", \"b\": \"1\"}", Files.readString(mod.resolve(LANG)));
	}

	@Test
	void aFileThatWasNewWhenItFailedKeepsAllItsKeys() throws IOException, PackJson.Refused {
		Path pack = Files.createDirectories(world.resolve("datapacks/ucm")), mod = langFolder("{ broken");
		save(pack, null, "{\"a\": \"1\"}");
		save(pack, "{\"a\": \"1\"}", "{\"a\": \"2\"}");
		Files.writeString(mod.resolve(LANG), "{\"mine\": \"1\"}");
		save(pack, "{\"a\": \"2\"}", "{\"a\": \"2\", \"b\": \"1\"}");
		assertEquals("{\"mine\": \"1\", \"a\": \"2\", \"b\": \"1\"}", Files.readString(mod.resolve(LANG)));
	}

	@Test
	void overwritesEveryKeyThatIsLeft() throws IOException, PackJson.Refused {
		Path pack = Files.createDirectories(world.resolve("datapacks/ucm")), mod = langFolder("{\"k\": \"by hand\"}");
		assertEquals(List.of(PackMirrors.CHANGED), save(pack, "{\"k\": \"1\"}", "{\"k\": \"2\", \"n\": \"1\"}"));
		assertEquals(List.of(PackMirrors.CHANGED), save(pack, "{\"k\": \"2\", \"n\": \"1\"}", "{\"k\": \"3\", \"n\": \"1\"}"));
		Map<String, byte[]> picked = Map.of(LANG, "{\"k\": \"2\", \"n\": \"1\"}".getBytes(StandardCharsets.UTF_8));
		assertEquals(List.of("ucm.editor.mirror.copied"), messages(PackMirrors.copy(settings, pack, picked, FolderMirror::overwrite)));
		assertEquals("{\"k\": \"3\", \"n\": \"1\"}", Files.readString(mod.resolve(LANG)));
	}

	// Keep it leaves k alone, later saves still have to get through
	@Test
	void aKeptKeyDoesNotHoldBackTheOthers() throws IOException, PackJson.Refused {
		Path pack = Files.createDirectories(world.resolve("datapacks/ucm")), mod = langFolder("{\"k\": \"by hand\", \"n\": \"1\"}");
		assertEquals(List.of(PackMirrors.CHANGED), save(pack, "{\"k\": \"1\", \"n\": \"1\"}", "{\"k\": \"2\", \"n\": \"2\"}"));
		assertEquals("{\"k\": \"by hand\", \"n\": \"2\"}", Files.readString(mod.resolve(LANG)));
		assertEquals(List.of(PackMirrors.CHANGED), save(pack, "{\"k\": \"2\", \"n\": \"2\"}", "{\"k\": \"2\", \"n\": \"3\"}"));
		assertEquals("{\"k\": \"by hand\", \"n\": \"3\"}", Files.readString(mod.resolve(LANG)));

		// taking the pack's text over by hand settles it
		Files.writeString(mod.resolve(LANG), "{\"k\": \"2\", \"n\": \"3\"}");
		assertEquals(List.of("ucm.editor.mirror.copied"), save(pack, "{\"k\": \"2\", \"n\": \"3\"}", "{\"k\": \"4\"}"));
		assertEquals("{\"k\": \"4\"}", Files.readString(mod.resolve(LANG)));
	}

	private Path langFolder(String text) throws IOException, PackJson.Refused {
		Path mod = temp.resolve("mod");
		Files.createDirectories(mod.resolve(LANG).getParent());
		Files.writeString(mod.resolve(LANG), text);
		settings.store("file/ucm", new MirrorSettings.Copy(mod, Map.of()));
		return mod;
	}

	private List<String> save(Path pack, @Nullable String before, String now) throws IOException {
		Files.createDirectories(pack.resolve(LANG).getParent());
		Files.writeString(pack.resolve(LANG), now);
		Map<String, byte[]> saved = new HashMap<>();
		saved.put(LANG, before == null ? null : before.getBytes(StandardCharsets.UTF_8));
		return messages(PackMirrors.copy(settings, pack, saved, FolderMirror::sync));
	}

	private static List<String> messages(List<PackMirrors.State> states) {
		return states.stream().map(PackMirrors.State::message).toList();
	}

	@Test
	void neverWritesThroughALinkInTheWorld() throws IOException, PackJson.Refused {
		Path outside = Files.writeString(temp.resolve("outside"), "mine");
		settings.store("file/ucm", new MirrorSettings.Copy(temp, Map.of()));
		try (var files = Files.list(world)) {
			Path mark = files.findFirst().orElseThrow();
			Files.delete(mark);
			Files.createSymbolicLink(mark, outside);
		}
		settings.store("file/ucm", new MirrorSettings.Copy(temp, Map.of()));
		assertEquals("mine", Files.readString(outside));
		assertNotNull(settings.find("file/ucm"));
	}
}
