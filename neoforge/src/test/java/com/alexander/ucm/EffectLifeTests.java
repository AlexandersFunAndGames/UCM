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
			Map.of(), Set.of(), id -> new Parser(id, errors)).get(ResourceLocation.parse("test:hit"));
		assertEquals(List.of(), errors);
		EffectFile.Sound sound = (EffectFile.Sound) file.layers().getFirst();
		assertEquals(1, new EffectLife(file, Map.of("damage", 8F), RandomSource.create(1)).get(sound.volume()), 0.0001);
		assertEquals(10, new EffectLife(file, Map.of("damage", 1000F), RandomSource.create(1)).get(sound.volume()));
	}
}
