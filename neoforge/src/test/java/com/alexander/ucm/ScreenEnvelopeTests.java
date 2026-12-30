package com.alexander.ucm;

import com.alexander.ucm.effect.EffectFile;
import net.minecraft.world.phys.Vec2;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScreenEnvelopeTests {
	private static final float NEVER = Float.POSITIVE_INFINITY;

	private static EffectFile.Screen screen(float fadeIn, float length, float fadeOut) {
		return new EffectFile.Screen(0, null, EffectFile.Screen.Look.TINT, 0, null, fadeIn, length, fadeOut, EffectFile.Blend.NORMAL, null, 0, Vec2.ZERO, 0, null, Map.of(),
			EffectFile.Who.SELF);
	}

	@Test
	void itFadesInStaysAndFadesOut() {
		EffectFile.Screen screen = screen(1, 2, 0.5F);
		assertEquals(0, screen.envelope(0, false, NEVER), 0.001);
		assertEquals(0.5, screen.envelope(0.5F, false, NEVER), 0.001);
		assertEquals(1, screen.envelope(2, false, NEVER), 0.001);
		assertEquals(0.5, screen.envelope(3.25F, false, NEVER), 0.001);
		assertEquals(0, screen.envelope(4, false, NEVER), 0.001);
		// no fades, on from the first moment and off at the end
		assertEquals(1, screen(0, 1, 0).envelope(0, false, NEVER), 0.001);
		assertEquals(0, screen(0, 1, 0).envelope(1, false, NEVER), 0.001);
	}

	@Test
	void aHeldOneStaysUntilItIsStopped() {
		EffectFile.Screen screen = screen(1, 0, 0.5F);
		assertEquals(1, screen.envelope(5000, true, NEVER), 0.001);
		assertEquals(0.5, screen.envelope(0.5F, true, 0.5F), 0.001);
		assertEquals(0.25, screen.envelope(0.75F, true, 0.5F), 0.001);
		assertEquals(0, screen.envelope(1.5F, true, 0.5F), 0.001);
	}
}
