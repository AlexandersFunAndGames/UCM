package com.alexander.ucm;

import com.alexander.ucm.attack.AttackBlockers;
import net.minecraft.world.entity.player.Player;
import org.junit.jupiter.api.Test;

import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AttackBlockerTests {
	@Test
	void aBlockerStopsAttacksUntilItIsRemoved() {
		assertTrue(AttackBlockers.allows(null));
		Predicate<Player> blocker = player -> true;
		AttackBlockers.add(blocker);
		assertFalse(AttackBlockers.allows(null));
		AttackBlockers.remove(blocker);
		assertTrue(AttackBlockers.allows(null));
	}
}
