package com.alexander.ucm;

import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.EffectLife;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EffectLifeTests {
	@Test
	void volumeFollowsAPassedValueUpToItsLimit() {
		List<LoadError> errors = new ArrayList<>();
		ResourceLocation path = ResourceLocation.parse("test:effects/hit");
		EffectFile file = EffectFile.load(Map.of(path, JsonParser.parseString("""
				{"values": {"damage": 1}, "layers": [{"type": "sound", "sound": "minecraft:entity.pig.ambient", "volume": "0.6 + v.damage / 20"}]}""")),
			Map.of(), Set.of(), null, id -> new Parser(id, errors)).get(ResourceLocation.parse("test:hit"));
		assertEquals(List.of(), errors);
		EffectFile.Sound sound = (EffectFile.Sound) file.layers().getFirst();
		assertEquals(1, new EffectLife(file, Map.of("damage", 8F), RandomSource.create(1)).get(sound.volume()), 0.0001);
		assertEquals(10, new EffectLife(file, Map.of("damage", 1000F), RandomSource.create(1)).get(sound.volume()));
	}

	@Test
	void hitstopLengthStaysUnderASecond() {
		EffectFile file = load("""
			{"values": {"damage": 0}, "layers": [{"type": "hitstop", "length": "0.06 + v.damage / 100"}]}""");
		EffectFile.Hitstop hitstop = (EffectFile.Hitstop) file.layers().getFirst();
		assertEquals(0.1, new EffectLife(file, Map.of("damage", 4F), RandomSource.create(1)).get(hitstop.length()), 0.0001);
		assertEquals(1, new EffectLife(file, Map.of("damage", 1000F), RandomSource.create(1)).get(hitstop.length()));
	}

	@Test
	void layersPlayOnlyForTheirMaterials() {
		List<EffectFile.Layer> layers = load("""
			{"layers": [{"type": "flash", "material": "ucm:metal"}, {"type": "flash", "except_material": "ucm:metal"},
				{"type": "flash", "weapon": ["ucm:metal"]}, {"type": "flash", "except_weapon": "ucm:metal"}]}""").layers();
		ResourceLocation metal = ResourceLocation.parse("ucm:metal"), flesh = ResourceLocation.parse("ucm:flesh");
		for (ResourceLocation id : new ResourceLocation[]{metal, flesh, null}) {
			boolean isMetal = metal.equals(id);
			assertEquals(isMetal, layers.get(0).filter().plays(id, null), "material " + id);
			assertEquals(!isMetal, layers.get(1).filter().plays(id, null), "except_material " + id);
			assertEquals(isMetal, layers.get(2).filter().plays(null, id), "weapon " + id);
			assertEquals(!isMetal, layers.get(3).filter().plays(null, id), "except_weapon " + id);
		}
	}

	private static EffectFile load(String json) {
		List<LoadError> errors = new ArrayList<>();
		EffectFile file = EffectFile.load(Map.of(ResourceLocation.parse("test:effects/hit"), JsonParser.parseString(json)),
			Map.of(), Set.of(), null, id -> new Parser(id, errors)).get(ResourceLocation.parse("test:hit"));
		assertEquals(List.of(), errors);
		return file;
	}
}
