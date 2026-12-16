package com.alexander.ucm.forge;

import net.minecraftforge.fml.common.Mod;
import com.alexander.ucm.Constants;
import com.alexander.ucm.UCM;

@Mod(Constants.MOD_ID)
public class UCMForge {
	public UCMForge() {
		UCM.init();
	}
}
