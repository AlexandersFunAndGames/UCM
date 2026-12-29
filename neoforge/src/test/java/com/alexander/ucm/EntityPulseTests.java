package com.alexander.ucm;

import com.alexander.ucm.effect.EffectFile;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EntityPulseTests {
	@Test
	void noPulseStaysFull() {
		for (float age = 0; age < 3; age += 0.07F) assertEquals(1, EffectFile.EntityLook.pulse(age, 0, 0.5F), 0.001);
	}

	@Test
	void itSwingsBetweenFullAndTheDepth() {
		assertEquals(1, EffectFile.EntityLook.pulse(0, 2, 0.5F), 0.001);
		assertEquals(0.5, EffectFile.EntityLook.pulse(0.25F, 2, 0.5F), 0.001);
		assertEquals(1, EffectFile.EntityLook.pulse(0.5F, 2, 0.5F), 0.001);
		for (float age = 0; age < 3; age += 0.013F) {
			float factor = EffectFile.EntityLook.pulse(age, 2, 0.5F);
			assertTrue(factor >= 0.499F && factor <= 1.001F, "at " + age + " it is " + factor);
		}
	}
}
