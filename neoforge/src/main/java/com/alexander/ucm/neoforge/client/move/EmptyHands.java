package com.alexander.ucm.neoforge.client.move;

import com.alexander.ucm.move.ThrownWeapon;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;

import javax.annotation.Nullable;

public final class EmptyHands {
	private static final int WAIT = 20;
	private static final IntSet THROWERS = new IntOpenHashSet();
	private static long waiting;
	@Nullable
	private static Item thrownItem;
	@Nullable
	private static ThrownWeapon own;

	static void threw(LocalPlayer player) {
		waiting = player.level().getGameTime() + WAIT;
		thrownItem = player.getMainHandItem().getItem();
	}

	static void tick(LocalPlayer player) {
		if (!player.getMainHandItem().is(thrownItem)) stopWaiting();
	}

	static void stopWaiting() {
		waiting = 0;
	}

	public static void spawned(ThrownWeapon weapon) {
		THROWERS.add(weapon.ownerId());
		if (weapon.ownerId() != Minecraft.getInstance().player.getId()) return;
		waiting = 0;
		own = weapon;
	}

	public static void gone(ThrownWeapon weapon) {
		THROWERS.remove(weapon.ownerId());
		if (weapon == own) own = null;
	}

	static boolean canRecall() {
		return own != null && own.canRecall();
	}

	public static boolean has(LivingEntity entity) {
		return THROWERS.contains(entity.getId())
			|| entity == Minecraft.getInstance().player && entity.level().getGameTime() < waiting && entity.getMainHandItem().is(thrownItem);
	}

	public static boolean off(LivingEntity entity) {
		return entity instanceof Player && ClientMoves.moves(entity).twoHanded(entity);
	}

	public static void clear() {
		THROWERS.clear();
		own = null;
		waiting = 0;
	}

	private EmptyHands() {
	}
}
