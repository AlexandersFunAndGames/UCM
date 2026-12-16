package com.alexander.ucm.fabric;

import net.fabricmc.api.ModInitializer;
import com.alexander.ucm.UCM;

public class UCMFabric implements ModInitializer {
	@Override
	public void onInitialize() {
		UCM.init();
	}
}
