package com.alexander.ucm.neoforge.api;

import com.alexander.ucm.attack.AttackBlockers;
import net.minecraft.world.entity.player.Player;

import java.util.function.Predicate;

/** Keeps UCM from attacking while your mod needs the player. Return true to block, the click then goes to vanilla. It's asked on the client before an attack starts and on the server when it gets a hit. */
@FunctionalInterface
public interface AttackBlocker extends Predicate<Player> {
	/** Adds a blocker. Call it during mod setup. */
	static void register(AttackBlocker blocker) {
		AttackBlockers.add(blocker);
	}
}
