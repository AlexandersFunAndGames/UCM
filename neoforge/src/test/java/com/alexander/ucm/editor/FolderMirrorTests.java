package com.alexander.ucm.editor;

import net.minecraft.util.GsonHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FolderMirrorTests {
	private static final String EVENT = "data/a/ucm/events/hit.json", LANG = "assets/a/lang/en_us.json", SOUNDS = "assets/a/sounds.json";

	@TempDir
	Path temp;
	private Path pack, target;
	private FolderMirror mirror;

	@BeforeEach
	void folders() throws IOException {
		pack = Files.createDirectories(temp.resolve("world/datapacks/a"));
		target = Files.createDirectories(temp.resolve("mod/resources")).toRealPath();
		mirror = new FolderMirror(pack, target, new HashMap<>(), new HashMap<>());
	}

	@Test
	void copiesASaveButNeverOverAChangedFile() throws IOException, PackJson.Refused {
		write(pack, EVENT, "one");
		assertTrue(mirror.sync(EVENT, null));
		assertEquals("one", read(target, EVENT));
		write(pack, EVENT, "two");
		mirror.sync(EVENT, bytes("one"));
		assertEquals("two", read(target, EVENT));

		write(target, EVENT, "by hand");
		write(pack, EVENT, "three");
		assertThrows(PackJson.Refused.class, () -> mirror.sync(EVENT, bytes("two")));
		assertEquals("by hand", read(target, EVENT));

		write(pack, "pack.mcmeta", "{}");
		assertFalse(mirror.sync("pack.mcmeta", null));
		assertFalse(Files.exists(target.resolve("pack.mcmeta")));
	}

	// a failed copy, another player's save, git on Windows
	@Test
	void onlyRealChangesCountAsChanged() throws IOException, PackJson.Refused {
		write(pack, EVENT, "{\"a\": 1}");
		mirror.sync(EVENT, null);
		write(target, EVENT, "{\r\n  \"a\": 1\r\n}\r\n");
		write(pack, EVENT, "{\"a\": 3}");
		assertEquals(List.of(), mirror.conflicts());
		mirror.sync(EVENT, bytes("{\"a\": 2}"));
		assertEquals("{\"a\": 3}", read(target, EVENT));

		write(target, EVENT, "{\"a\": 3} // by hand");
		write(pack, EVENT, "{\"a\": 4}");
		assertThrows(PackJson.Refused.class, () -> mirror.sync(EVENT, bytes("{\"a\": 3}")));
		mirror.overwrite(EVENT, bytes("{\"a\": 3}"));
		assertEquals("{\"a\": 4}", read(target, EVENT));
	}

	@Test
	void countsDifferentFilesBeforeCopyingEverything() throws IOException, PackJson.Refused {
		write(pack, EVENT, "ours");
		write(pack, "data/a/ucm/events/same.json", "same");
		write(pack, LANG, "{\"a\": \"1\"}");
		write(pack, "pack.mcmeta", "{}");
		write(target, EVENT, "theirs");
		write(target, "data/a/ucm/events/same.json", "same");
		write(target, LANG, "{\"b\": \"2\"}");

		assertEquals(List.of(EVENT), mirror.conflicts());
		assertEquals("theirs", read(target, EVENT));
		mirror.copyAll();
		assertEquals("ours", read(target, EVENT));
		assertFalse(Files.exists(target.resolve("pack.mcmeta")));
	}

	@Test
	void deletesOnlyWhatStillEqualsThePack() throws IOException, PackJson.Refused {
		write(target, EVENT, "ours");
		mirror.sync(EVENT, bytes("ours"));
		assertFalse(Files.exists(target.resolve(EVENT)));

		write(target, EVENT, "by hand");
		assertEquals("ucm.editor.mirror.failed.left",
			assertThrows(PackJson.Refused.class, () -> mirror.sync(EVENT, bytes("ours"))).getMessage());
		assertEquals("by hand", read(target, EVENT));
	}

	@Test
	void mergesLangAndSoundsByKey() throws IOException, PackJson.Refused {
		write(target, LANG, "{\"theirs\": \"kept\", \"shared\": \"old\"}");
		write(pack, LANG, "{\"shared\": \"new\", \"ours\": \"added\"}");
		mirror.sync(LANG, bytes("{\"shared\": \"old\"}"));
		assertEquals(GsonHelper.parse("{\"theirs\": \"kept\", \"shared\": \"new\", \"ours\": \"added\"}"), GsonHelper.parse(read(target, LANG)));

		// a removed key goes too, a deleted file leaves the other keys
		String before = read(pack, LANG);
		write(pack, LANG, "{\"shared\": \"new\"}");
		mirror.sync(LANG, bytes(before));
		assertEquals(GsonHelper.parse("{\"theirs\": \"kept\", \"shared\": \"new\"}"), GsonHelper.parse(read(target, LANG)));
		Files.delete(pack.resolve(LANG));
		mirror.sync(LANG, bytes("{\"shared\": \"new\"}"));
		assertEquals(GsonHelper.parse("{\"theirs\": \"kept\"}"), GsonHelper.parse(read(target, LANG)));

		write(target, SOUNDS, "{\"theirs\": {\"sounds\": [\"a:x\"]}}");
		write(pack, SOUNDS, "{\"ours\": {\"sounds\": [\"a:y\"]}}");
		mirror.sync(SOUNDS, null);
		assertEquals(2, GsonHelper.parse(read(target, SOUNDS)).size());

		write(target, SOUNDS, "not json");
		assertThrows(PackJson.Refused.class, () -> mirror.sync(SOUNDS, null));
		assertEquals("not json", read(target, SOUNDS));
	}

	@Test
	void leavesKeysTheSaveDidNotTouch() throws IOException, PackJson.Refused {
		write(target, LANG, "{\"a\": \"by hand\", \"b\": \"1\"}");
		write(pack, LANG, "{\"a\": \"1\", \"b\": \"2\"}");
		mirror.sync(LANG, bytes("{\"a\": \"1\", \"b\": \"1\"}"));
		assertEquals("{\"a\": \"by hand\", \"b\": \"2\"}", read(target, LANG));

		write(pack, LANG, "{\"a\": \"2\", \"b\": \"3\"}");
		assertEquals("ucm.editor.mirror.failed.changed",
			assertThrows(PackJson.Refused.class, () -> mirror.sync(LANG, bytes("{\"a\": \"1\", \"b\": \"2\"}"))).getMessage());
		assertEquals("{\"a\": \"by hand\", \"b\": \"3\"}", read(target, LANG));
	}

	@Test
	void keepsTheFormatOfALangFile() throws IOException, PackJson.Refused {
		String odd = "  \"list\": [\"a\",   \"b\"],\r\n\r\n  \"caf\\u00e9\": \"\\u00e9 {,}\",\r\n";
		write(target, SOUNDS, "{\r\n" + odd + "  \"old\": \"1\",\r\n  \"gone\": 1\r\n}");
		write(pack, SOUNDS, "{\"old\": \"2\", \"new\": {\"sounds\": [\"a:x\"]}}");
		mirror.sync(SOUNDS, bytes("{\"old\": \"1\", \"gone\": 1}"));
		assertEquals("{\r\n" + odd + "  \"old\": \"2\",\r\n  \"new\": {\r\n    \"sounds\": [\r\n      \"a:x\"\r\n    ]\r\n  }\r\n}",
			read(target, SOUNDS));

		write(target, LANG, "{}\n");
		write(pack, LANG, "{\"a\": \"1\"}");
		mirror.sync(LANG, null);
		assertEquals("{\n\t\"a\": \"1\"\n}\n", read(target, LANG));
	}

	@Test
	void refusesLinksThatLeadOut() throws IOException {
		Path outside = Files.createDirectories(temp.resolve("outside"));
		Files.createSymbolicLink(target.resolve("data"), outside);
		write(pack, EVENT, "one");
		assertThrows(PackJson.Refused.class, () -> mirror.sync(EVENT, null));
		assertThrows(PackJson.Refused.class, mirror::copyAll);
		assertFalse(Files.exists(outside.resolve("a")));

		Files.delete(target.resolve("data"));
		write(outside, "file", "outside");
		Files.createDirectories(target.resolve(EVENT).getParent());
		Files.createSymbolicLink(target.resolve(EVENT), outside.resolve("file"));
		assertThrows(PackJson.Refused.class, () -> mirror.sync(EVENT, bytes("outside")));
		assertEquals("outside", read(outside, "file"));
	}

	@Test
	void checksTheTypedFolder() throws IOException, PackJson.Refused {
		Path world = temp.resolve("world"), game = temp.resolve("game"), mods = Files.createDirectories(game.resolve("mods"));
		Path project = Files.createDirectories(temp.resolve("project/src/main/resources")).toRealPath();
		assertEquals(target, FolderMirror.check(target.toString(), world, game));
		assertEquals(project, FolderMirror.check(temp.resolve("project").toString(), world, game));
		Files.createDirectories(temp.resolve("project/data"));
		assertEquals(project, FolderMirror.check(temp.resolve("project").toString(), world, game));

		Path link = Files.createSymbolicLink(temp.resolve("link"), pack);
		for (String bad : new String[] {"", "resources", temp.resolve("nowhere").toString(), world.toString(), pack.toString(), link.toString(),
			mods.toString(), temp.toString(), game.toString()}) {
			assertThrows(PackJson.Refused.class, () -> FolderMirror.check(bad, world, game), bad);
		}
	}

	private static byte[] bytes(String text) {
		return text.getBytes(StandardCharsets.UTF_8);
	}

	private static String read(Path root, String path) throws IOException {
		return Files.readString(root.resolve(path));
	}

	private static void write(Path root, String path, String text) throws IOException {
		Path file = root.resolve(path);
		Files.createDirectories(file.getParent());
		Files.writeString(file, text);
	}
}
