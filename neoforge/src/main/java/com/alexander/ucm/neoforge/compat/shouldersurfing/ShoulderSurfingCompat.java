package com.alexander.ucm.neoforge.compat.shouldersurfing;

import com.alexander.ucm.neoforge.client.move.LocalAttacks;
import com.alexander.ucm.neoforge.client.move.LocalLock;
import com.github.exopandora.shouldersurfing.api.client.event.ComputeCameraCouplingEvent;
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
		// a free camera wouldn't follow the turn to the target
		eventBus.register((ComputeCameraCouplingEvent event) -> {
			if (LocalLock.locked()) event.setResult(true);
		});
	}
}
