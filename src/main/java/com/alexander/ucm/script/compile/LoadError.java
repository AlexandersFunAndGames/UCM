package com.alexander.ucm.script.compile;

import com.alexander.ucm.script.Where;
import net.minecraft.resources.ResourceLocation;

public record LoadError(ResourceLocation file, String path, String message) {
	public LoadError(Where where, String message) {
		this(where.file(), where.path(), message);
	}

	@Override
	public String toString() {
		return new Where(file, path) + ": " + message;
	}
}
