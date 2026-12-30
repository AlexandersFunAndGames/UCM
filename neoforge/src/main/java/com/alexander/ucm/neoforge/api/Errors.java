package com.alexander.ucm.neoforge.api;

@FunctionalInterface
public interface Errors {
	/** Reports a load error at one of the layer's keys. The effect file won't load. */
	void fail(String key, String message);
}
