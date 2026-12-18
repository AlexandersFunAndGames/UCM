package com.alexander.ucm;

import com.alexander.ucm.move.Move;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class MoveTests {
	private static Move move(int length, float... durations) {
		List<Move.Phase> phases = new ArrayList<>();
		for (int i = 0; i < durations.length; i++) phases.add(new Move.Phase("p" + i, durations[i], null, null, null, false, null, null, null));
		return new Move(ResourceLocation.fromNamespaceAndPath("test", "move"), phases, 0, length);
	}

	@Test
	void ticksStayTicksWithoutLength() {
		assertArrayEquals(new int[] {3, 5, 2}, move(0, 3, 5, 2).durations(1.6));
	}

	@Test
	void swordSpeedScalesWeights() {
		int[] ticks = move(Move.ATTACK_SPEED, 1, 1, 2).durations(1.6);
		assertArrayEquals(new int[] {3, 3, 7}, ticks);
		assertEquals(13, Arrays.stream(ticks).sum());
	}

	@Test
	void axeSpeedIsTwentyTicks() {
		assertEquals(20, Arrays.stream(move(Move.ATTACK_SPEED, 1, 3, 1).durations(1.0)).sum());
	}

	@Test
	void fixedLengthKeepsTotal() {
		assertArrayEquals(new int[] {3, 4, 3}, move(10, 1, 1, 1).durations(4));
	}

	@Test
	void everyPhaseGetsATick() {
		assertArrayEquals(new int[] {1, 4, 1}, move(Move.ATTACK_SPEED, 0.1f, 10, 0.1f).durations(4));
	}

	@Test
	void zeroSpeedIsCapped() {
		assertEquals(1200, Arrays.stream(move(Move.ATTACK_SPEED, 1, 1).durations(0)).sum());
	}
}
