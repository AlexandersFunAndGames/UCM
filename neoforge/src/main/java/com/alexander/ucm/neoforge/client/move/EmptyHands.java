package com.alexander.ucm.neoforge.client.move;

import com.alexander.ucm.move.ThrownWeapon;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

public final class EmptyHands {
	private static final int WAIT = 20;
	private static final IntSet THROWERS = new IntOpenHashSet();
	private static long waiting;

	static void threw(LocalPlayer player) {
		waiting = player.level().getGameTime() + WAIT;
	}

	static void stopWaiting() {
		waiting = 0;
	}

	public static void spawned(ThrownWeapon weapon) {
		THROWERS.add(weapon.ownerId());
		if (weapon.ownerId() == Minecraft.getInstance().player.getId()) waiting = 0;
	}

	public static void gone(ThrownWeapon weapon) {
		THROWERS.remove(weapon.ownerId());
	}

	public static boolean has(LivingEntity entity) {
		return THROWERS.contains(entity.getId()) || entity == Minecraft.getInstance().player && entity.level().getGameTime() < waiting;
	}

	public static boolean off(LivingEntity entity) {
		return entity instanceof Player && ClientMoves.moves(entity).twoHanded(entity);
	}

	public static void clear() {
		THROWERS.clear();
		waiting = 0;
	}

	private EmptyHands() {
	}
}
