package com.alexander.ucm;

import com.alexander.ucm.platform.PlatformHelper;

public final class UCM {

	public static void init() {
		Constants.LOGGER.info("{} {} initializing on {}", Constants.MOD_NAME,
			PlatformHelper.getInstance().getModVersion(),
			PlatformHelper.getInstance().getPlatformName());
	}

	private UCM() {
	}
}
