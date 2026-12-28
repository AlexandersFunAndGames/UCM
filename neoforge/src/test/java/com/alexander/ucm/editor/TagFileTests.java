package com.alexander.ucm.editor;

import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TagFileTests {
	private static String path(String id) {
		assertTrue(EditorFiles.isSafe(id, EditorFiles.FOLDERS), id);
		return EditorFiles.target(Path.of("pack"), ResourceLocation.parse(id)).toString().replace('\\', '/');
	}

	@Test
	void tagsSitNextToTheUcmFolder() {
		assertEquals("pack/data/minecraft/tags/entity_type/undead.json", path("minecraft:tags/entity_type/undead"));
		assertEquals("pack/data/mine/tags/item/swords/big.json", path("mine:tags/item/swords/big"));
		assertEquals("pack/data/mine/ucm/tables/damage.json", path("mine:tables/damage"));
		for (String bad : List.of("mine:tags/block/logs", "mine:tags/item", "mine:tags/item/", "mine:tags/item/../../x", "mine:tags/item/../block/x")) {
			assertFalse(EditorFiles.isSafe(bad, EditorFiles.FOLDERS), bad);
		}
	}

	private static List<String> errors(String json) {
		return TagFiles.check(ResourceLocation.parse("mine:tags/item/a"), JsonParser.parseString(json)).stream().map(LoadError::path).toList();
	}

	@Test
	void onlyRealTagFilesPass() {
		assertEquals(List.of(),
			errors("{\"replace\": true, \"values\": [\"minecraft:stick\", \"#minecraft:swords\", {\"id\": \"other:thing\", \"required\": false}]}"));
		assertEquals(List.of("values[1]"), errors("{\"values\": [\"minecraft:stick\", 5]}"));
		assertEquals(List.of("values[0].required", "values[1].id", "values[2]"),
			errors("{\"values\": [{\"id\": \"a:b\", \"required\": \"no\"}, {\"required\": false}, \"Big Stick\"]}"));
		assertEquals(List.of("replace", "values"), errors("{\"replace\": 1}"));
		assertEquals(List.of(""), errors("{\"values\": [], \"remove\": \"minecraft:stick\"}"));
	}

	@Test
	void aTagCantBeInItself() {
		String json = "{\"values\": [\"minecraft:stick\", \"#mine:a\", {\"id\": \"#mine:a\", \"required\": false}, {\"id\": \"#mine:a\"}]}";
		List<LoadError> errors = TagFiles.check(ResourceLocation.parse("mine:tags/item/a"), JsonParser.parseString(json));
		assertEquals(List.of("values[1]", "values[3]"), errors.stream().map(LoadError::path).toList());
	}
}
