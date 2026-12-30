package com.alexander.ucm;

import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class EffectPreviewTests {
	private static final ResourceLocation PATH = ResourceLocation.parse("test:effects/hit"), ID = ResourceLocation.parse("test:hit");

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void theFormsJsonParsesLikeTheSavedFile() {
		String text = """
			{"values": {"damage": 2}, "layers": [{"type": "screen", "look": "tint", "color": "#ff0000", "length": 2}]}""";
		List<LoadError> errors = new ArrayList<>();
		EffectFile saved = EffectFile.load(Map.of(PATH, JsonParser.parseString(text)), Map.of(), Set.of(), null, id -> new Parser(id, errors)).get(ID);
		EffectFile shown = EffectFile.preview(PATH, ScriptFile.decode(PATH, JsonParser.parseString(text)).encode(), Map.of(), errors);
		assertEquals(List.of(), errors);
		assertEquals(ID, shown.id());
		assertEquals(saved.id(), shown.id());
		assertEquals(saved.json(), shown.json());
		assertEquals(saved.values().defaults(), shown.values().defaults());
		assertEquals(0xff0000, ((EffectFile.Screen) shown.layers().getFirst()).color());
		assertEquals(2, ((EffectFile.Screen) shown.layers().getFirst()).length());
	}

	@Test
	void aLoadErrorGivesNoEffectAndItsText() {
		List<LoadError> errors = new ArrayList<>();
		assertNull(EffectFile.preview(PATH, JsonParser.parseString("""
			{"layers": [{"type": "screen", "look": "nothing"}]}"""), Map.of(), errors));
		assertEquals(PATH, errors.getFirst().file());
		assertEquals("layers[0].look", errors.getFirst().path());
		assertEquals("use \"tint\", \"flash\", \"vignette\", \"texture\", \"bars\", \"desaturate\", \"blur\", \"radial_blur\", \"color_split\", "
			+ "\"distort\" or \"shader\"", errors.getFirst().message());
	}

	@Test
	void aPreviewIsHeldPastItsLastLayer() {
		assertEquals(5, hold("""
			{"type": "sound", "sound": "ui.button.click", "loop": true},
			{"type": "particle", "particle": "minecraft:flame", "time": 4}"""));
		assertEquals(11, hold("""
			{"type": "sound", "sound": "ui.button.click", "loop": true},
			{"type": "particle", "particle": "minecraft:flame", "every": 0.5, "until": 10}"""));
		assertEquals(3, hold("""
			{"type": "entity", "look": "outline", "length": 0},
			{"type": "sound", "sound": "ui.button.click"}"""));
		assertEquals(0, hold("""
			{"type": "sound", "sound": "ui.button.click"},
			{"type": "screen", "look": "flash", "length": 0.1, "fade_out": 0.2},
			{"type": "entity", "look": "tint", "length": 0.1, "fade_out": 0.2}"""));
	}

	private static float hold(String layers) {
		List<LoadError> errors = new ArrayList<>();
		EffectFile file = EffectFile.preview(PATH, JsonParser.parseString("{\"layers\": [" + layers + "]}"), Map.of(), errors);
		assertEquals(List.of(), errors);
		return file.previewHold();
	}
}
