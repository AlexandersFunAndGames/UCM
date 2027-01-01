package com.alexander.ucm.attack;

import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

public final class AttackBlockers {
	private static final List<Predicate<Player>> BLOCKERS = new CopyOnWriteArrayList<>();

	// what's held uses left click itself, keys and use still attack
	private static final List<Predicate<Player>> BUTTON_OWNERS = new CopyOnWriteArrayList<>();

	public static void addButtonOwner(Predicate<Player> owner) {
		BUTTON_OWNERS.add(owner);
	}

	public static boolean ownsButton(Player player) {
		for (Predicate<Player> owner : BUTTON_OWNERS) {
			if (owner.test(player)) return true;
		}
		return false;
	}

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
