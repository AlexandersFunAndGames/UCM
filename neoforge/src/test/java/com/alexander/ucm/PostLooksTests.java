package com.alexander.ucm;

import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.PostLooks;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec2;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PostLooksTests {
	private static PostLooks.Running<String> running(String name, EffectFile.Screen.Look look, float amount, float size, String shader) {
		EffectFile.Screen layer = new EffectFile.Screen(0, null, look, 0, null, 0, 1, 0, EffectFile.Blend.NORMAL, null, size, new Vec2(0.5F, 0.5F), 1,
			shader == null ? null : ResourceLocation.parse(shader), Map.of(), EffectFile.Who.SELF);
		return new PostLooks.Running<>(layer, amount, name);
	}

	private static PostLooks.Running<String> blur(String name, float amount, float size) {
		return running(name, EffectFile.Screen.Look.BLUR, amount, size, null);
	}

	private static List<String> picked(List<PostLooks.Running<String>> running) {
		return PostLooks.pick(running).stream().map(PostLooks.Running::source).toList();
	}

	@Test
	void theStrongestOfALookWins() {
		List<PostLooks.Running<String>> picked = PostLooks.pick(List.of(blur("a", 0.2F, 0.01F), blur("b", 0.7F, 0.02F), blur("c", 0.4F, 0.03F)));
		assertEquals(1, picked.size());
		assertEquals(0.7F, picked.getFirst().amount());
		assertEquals(0.02F, picked.getFirst().layer().size());
		assertEquals(List.of(), picked(List.of(blur("a", 0, 0.01F), blur("b", 0, 0.02F))));
	}

	@Test
	void packShadersRunOncePerIdAfterTheBuiltInOnes() {
		assertEquals(List.of("distort", "gray", "second", "other"), picked(List.of(
			running("first", EffectFile.Screen.Look.SHADER, 0.2F, 0, "a:one"),
			running("gray", EffectFile.Screen.Look.DESATURATE, 1, 0, null),
			running("other", EffectFile.Screen.Look.SHADER, 1, 0, "a:two"),
			running("second", EffectFile.Screen.Look.SHADER, 0.5F, 0, "a:one"),
			running("distort", EffectFile.Screen.Look.DISTORT, 1, 0.02F, null),
			running("tint", EffectFile.Screen.Look.TINT, 1, 0, null))));
	}

	@Test
	void theOldestPackShaderIsDroppedPastFour() {
		assertEquals(List.of("b", "c", "d", "e"), picked(List.of("a", "b", "c", "d", "e").stream()
			.map(name -> running(name, EffectFile.Screen.Look.SHADER, 1, 0, "a:" + name)).toList()));
	}
}
