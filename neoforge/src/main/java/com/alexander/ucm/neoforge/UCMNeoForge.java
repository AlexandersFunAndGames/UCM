package com.alexander.ucm.neoforge;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import com.alexander.ucm.Constants;
import com.alexander.ucm.UCM;

@Mod(Constants.MOD_ID)
public class UCMNeoForge {
	public UCMNeoForge(IEventBus modEventBus) {
		UCM.init();
	}
}
