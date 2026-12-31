package com.alexander.ucm.editor;

import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.editor.anim.Rows;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecoveryTests {
	private static final ResourceLocation FILE = ResourceLocation.parse("ucmtest:animations/swings");

	private static JsonObject json(String text) {
		return JsonParser.parseString(text).getAsJsonObject();
	}

	@Test
	void entriesComeBackAsTheyWere(@TempDir Path folder) {
		Clip clip = new Clip(FILE, "animation.swing", json("{\"animation_length\": 1, \"bones\": {}}"));
		clip.grouped(() -> clip.json().addProperty("loop", true));
		clip.playedBy(new EditorFiles.Edit("ucm:attacks/swing", "swing", "{}", "null", false));
		Clip fresh = Clip.empty(FILE, "animation.fresh");
		Rows rows = new Rows(FILE, "animation.swing", json("{\"poses\": {\"head\": \"replace\"}}"), 1.5F);
		rows.saved(new JsonObject());
		List<Recovery.Entry> entries = List.of(
			new Recovery.Entry(Recovery.Kind.SCRIPT, "first", "ucm:ucm/events/hi", "", "{\"trigger\": ", "null", 0, null),
			Recovery.Entry.of("first", clip),
			Recovery.Entry.of("second", rows),
			Recovery.Entry.of("second", fresh));

		Path file = folder.resolve("world.json");
		Recovery.store(file, Recovery.write(new Recovery.Saved(1234, entries)));
		Recovery.Saved read = Recovery.load(file);
		assertEquals(1234, read.time());
		assertEquals(entries, read.entries());

		Draft back = read.entries().get(1).draft();
		assertEquals(clip.json(), back.json());
		assertEquals(clip.saved(), back.saved());
		assertEquals(clip.goal(), ((Clip) back).goal());
		assertTrue(back.dirty());
		assertFalse(back.isNew());
		assertTrue(read.entries().get(3).draft().isNew());
		Rows restored = (Rows) read.entries().get(2).draft();
		assertEquals(1.5F, restored.length());
		assertEquals(rows.json(), restored.json());

		Recovery.store(file, null);
		assertFalse(Files.exists(file));
	}

	@Test
	void goneAnimationsSaveAsNew() {
		Clip clip = new Clip(FILE, "animation.swing", json("{\"animation_length\": 1, \"bones\": {}}"));
		Rows rows = new Rows(FILE, "animation.swing", new JsonObject(), 1);
		Rows alone = new Rows(FILE, "animation.alone", new JsonObject(), 1);
		List<Recovery.Entry> entries = List.of(Recovery.Entry.of("p", clip), Recovery.Entry.of("p", rows), Recovery.Entry.of("p", alone));

		List<String> gone = new ArrayList<>();
		List<Draft> drafts = Recovery.drafts(entries, Map.of(FILE, json("{\"animations\": {}}")), gone);
		assertEquals(List.of("animation.alone"), gone);
		assertEquals(2, drafts.size());
		assertTrue(drafts.get(0).isNew());
		assertEquals(new JsonObject(), drafts.get(1).saved());

		gone.clear();
		JsonObject file = json("{\"animations\": {\"animation.swing\": {}, \"animation.alone\": {}}}");
		drafts = Recovery.drafts(entries, Map.of(FILE, file), gone);
		assertTrue(gone.isEmpty());
		assertEquals(3, drafts.size());
		assertFalse(drafts.get(0).isNew());
	}

	@Test
	void unreadableEntriesAreSetAside(@TempDir Path folder) throws IOException {
		Path file = folder.resolve("world.json");
		Files.writeString(file, "{\"time\": 1, \"entries\": [{\"pack\": \"p\"}]}");
		assertNull(Recovery.load(file));
		assertTrue(Files.exists(folder.resolve("world.json.broken")));
	}

	@Test
	void brokenFileIsSetAside(@TempDir Path folder) throws IOException {
		Path file = folder.resolve("world.json");
		Files.writeString(file, "{\"time\": 1, \"entr");
		assertNull(Recovery.load(file));
		assertFalse(Files.exists(file));
		assertTrue(Files.exists(folder.resolve("world.json.broken")));
	}

	@Test
	void brokenEntryIsLeftOut(@TempDir Path folder) throws IOException {
		Path file = folder.resolve("world.json");
		Files.writeString(file, """
			{"time": 1, "entries": [
				{"kind": "CLIP", "pack": "p", "file": "a:b", "name": "x", "json": "{", "saved": "null"},
				{"kind": "CLIP", "pack": "p", "file": "Not A File", "name": "x", "json": "{}", "saved": "null"},
				{"pack": "p"},
				7,
				{"kind": "SCRIPT", "pack": "p", "file": "a:b", "name": "", "json": "{", "saved": ""}
			]}
			""");
		assertEquals(List.of(new Recovery.Entry(Recovery.Kind.SCRIPT, "p", "a:b", "", "{", "", 0, null)), Recovery.load(file).entries());
	}
}
