package com.alexander.ucm.neoforge.api.client;

import com.alexander.ucm.neoforge.client.LayerPlayers;
import com.alexander.ucm.neoforge.client.move.LocalAttacks;
import net.minecraft.resources.ResourceLocation;

/** The client only part of the API. */
public final class UcmClientApi {
	/** Sets what plays a layer type added with LayerType.register. Call it during client setup. */
	public static void layerPlayer(ResourceLocation type, LayerPlayer player) {
		LayerPlayers.register(type, player);
	}

	/** Stops the attack your own player is in. */
	public static void stopAttack() {
		LocalAttacks.interrupt();
	}
}
