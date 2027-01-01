package com.alexander.ucm.neoforge.compat.spells;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public interface ManaSystem {
	float get(Player player);

	void set(ServerPlayer player, float mana);
}
