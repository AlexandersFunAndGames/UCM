package com.alexander.ucm.neoforge.compat.shouldersurfing;

import com.alexander.ucm.neoforge.client.move.LocalAttacks;
import com.github.exopandora.shouldersurfing.api.client.event.ComputePlayerAttackStateEvent;
import com.github.exopandora.shouldersurfing.api.event.IEventBus;
import com.github.exopandora.shouldersurfing.api.plugin.IShoulderSurfingPlugin;

// only Shoulder Surfing loads this, through shouldersurfing_plugin.json
public class ShoulderSurfingCompat implements IShoulderSurfingPlugin {
	@Override
	public void register(IEventBus eventBus) {
		// it only checks the attack key, a short click lets go mid swing
		eventBus.register((ComputePlayerAttackStateEvent event) -> {
			if (LocalAttacks.playing()) event.setResult(true);
		});
	}
}
