package com.alexander.ucm.input;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.platform.PlatformHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class HeldKeys {
	private static final int MAX_PRESSES = 16;
	private static final Map<UUID, Held> HELD = new HashMap<>();

	private static final class Held {
		private final Set<ResourceLocation> keys = new HashSet<>();
		private int tick;
		private int presses;
	}

	public static void set(Player player, ResourceLocation key, boolean down) {
		if (!Scripts.current().packKeys().containsKey(key)) return;
		Held held = HELD.computeIfAbsent(player.getUUID(), id -> new Held());
		if (!down) {
			if (held.keys.remove(key)) Triggers.KEY_RELEASED.fire(player, key, PlatformHelper.getInstance().stepBudget());
			return;
		}
		if (player.isSpectator() || !player.isAlive()) return;
		int tick = player.getServer().getTickCount();
		if (held.tick != tick) {
			held.tick = tick;
			held.presses = 0;
		}
		if (held.presses == MAX_PRESSES || !held.keys.add(key)) return;
		held.presses++;
		Triggers.KEY_PRESSED.fire(player, key, PlatformHelper.getInstance().stepBudget());
	}

	public static boolean held(Player player, ResourceLocation key) {
		Held held = HELD.get(player.getUUID());
		return held != null && held.keys.contains(key);
	}

	public static void keep(Set<ResourceLocation> keys) {
		HELD.values().forEach(held -> held.keys.retainAll(keys));
	}

	public static void forget(Player player) {
		HELD.remove(player.getUUID());
	}

	private HeldKeys() {
	}
}
