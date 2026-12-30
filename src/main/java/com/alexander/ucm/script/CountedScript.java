package com.alexander.ucm.script;

import com.alexander.ucm.Constants;

import javax.annotation.Nullable;

public abstract class CountedScript {
	private int failures;
	@Nullable
	private String firstFailure;

	public int failures() {
		return failures;
	}

	@Nullable
	public String firstFailure() {
		return firstFailure;
	}

	protected boolean countFailure(String kind, Object name, String message) {
		if (failures++ > 0) return false;
		firstFailure = message;
		Constants.LOGGER.error("UCM {} {} failed, further failures are only counted until the next reload: {}", kind, name, message);
		return true;
	}
}
