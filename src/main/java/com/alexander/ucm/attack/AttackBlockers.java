package com.alexander.ucm.attack;

import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

public final class AttackBlockers {
	private static final List<Predicate<Player>> BLOCKERS = new CopyOnWriteArrayList<>();

	public static void add(Predicate<Player> blocker) {
		BLOCKERS.add(blocker);
	}

	public static void remove(Predicate<Player> blocker) {
		BLOCKERS.remove(blocker);
	}

	public static boolean allows(Player player) {
		for (Predicate<Player> blocker : BLOCKERS) {
			if (blocker.test(player)) return false;
		}
		return true;
	}

	private AttackBlockers() {
	}
}
