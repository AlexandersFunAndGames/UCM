package com.alexander.ucm;

import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.EffectLife;
import com.alexander.ucm.neoforge.api.LayerType;
import com.alexander.ucm.neoforge.api.client.Playing;
import com.alexander.ucm.neoforge.api.client.UcmClientApi;
import com.alexander.ucm.neoforge.client.LayerPlayers;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LayerPlayerTests {
	@Test
	void aRegisteredPlayerGetsTheLayerAndItsValues() {
		ResourceLocation type = ResourceLocation.parse("test:mark");
		LayerType.register(type, (json, errors) -> json.get("text").getAsString());
		List<LoadError> errors = new ArrayList<>();
		EffectFile file = EffectFile.load(Map.of(ResourceLocation.parse("test:effects/mark"), JsonParser.parseString("""
				{"values": {"power": 1}, "layers": [{"type": "test:mark", "text": "hi"}]}""")),
			Map.of(), Set.of(), null, id -> new Parser(id, errors)).get(ResourceLocation.parse("test:mark"));
		assertEquals(List.of(), errors);
		EffectFile.Custom layer = (EffectFile.Custom) file.layers().getFirst();
		EffectLife life = new EffectLife(file, Map.of("power", 3F), RandomSource.create(1));

		assertNull(LayerPlayers.play(layer, life, null, Vec3.ZERO, null, true, 0));

		List<Playing> calls = new ArrayList<>();
		Runnable stop = () -> {};
		UcmClientApi.layerPlayer(type, playing -> {
			calls.add(playing);
			return stop;
		});
		assertEquals(stop, LayerPlayers.play(layer, life, null, new Vec3(1, 2, 3), null, true, 1.5F));
		assertThrows(IllegalStateException.class, () -> UcmClientApi.layerPlayer(type, playing -> null));
		assertEquals(1, calls.size());
		Playing playing = calls.getFirst();
		assertEquals("hi", playing.data());
		assertEquals(3, playing.value("power"));
		assertEquals(new Vec3(1, 2, 3), playing.position());
		assertEquals(true, playing.held());
		assertEquals(1.5F, playing.since());
	}
}
