package com.alexander.ucm.forge;

import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;
import com.alexander.ucm.Constants;
import com.alexander.ucm.platform.PlatformHelper;

import java.nio.file.Path;

public class ForgePlatformHelper implements PlatformHelper {
	@Override
	public String getPlatformName() {
		return "Forge";
	}

	@Override
	public boolean isModLoaded(String modId) {
		return ModList.get().isLoaded(modId);
	}

	@Override
	public String getModVersion() {
		return ModList.get().getModFileById(Constants.MOD_ID).versionString();
	}

	@Override
	public Path getConfigDir() {
		return FMLPaths.CONFIGDIR.get();
	}
}
