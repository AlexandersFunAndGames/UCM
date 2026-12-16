package com.alexander.ucm.script;

import net.minecraft.resources.ResourceLocation;

public record Where(ResourceLocation file, String path) {
	public Where child(String key) {
		return new Where(file, path.isEmpty() ? key : path + "." + key);
	}

	public Where index(int index) {
		return new Where(file, path + "[" + index + "]");
	}

	@Override
	public String toString() {
		return path.isEmpty() ? file.toString() : file + " at " + path;
	}
}
