package com.alexander.ucm.platform;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;

import java.nio.file.Path;

public interface PlatformHelper {

	static PlatformHelper getInstance() {
		return PlatformHelperImpl.INSTANCE;
	}

	String getPlatformName();

	boolean isModLoaded(String modId);

	boolean isDevelopmentEnvironment();

	boolean isClient();

	boolean isServer();

	String getModVersion();

	Path getConfigDir();

	<T> Registry<T> createRegistry(ResourceKey<Registry<T>> key);
}
