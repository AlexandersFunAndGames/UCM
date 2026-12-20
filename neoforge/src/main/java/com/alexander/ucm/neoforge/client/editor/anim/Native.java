package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation.Original;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.GeckoJson;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonObject;
import net.minecraft.Util;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

record Native(@Nullable Clip clip, String refused, Set<String> easings) {
	static Native open(Original original, JsonObject json) {
		Set<String> easings = new TreeSet<>();
		JsonObject copy = GeckoJson.copy(json, original, easings);
		List<LoadError> errors = new ArrayList<>();
		String name = path(original);
		if (Animations.parse(original.file(), name, copy, errors) == null) return new Native(null, errors.getFirst().path() + ": " + errors.getFirst().message(), easings);
		return new Native(new Clip(original.file(), name, copy), "", easings);
	}

	static String path(Original original) {
		return Util.sanitizeName(original.animation(), ResourceLocation::validPathChar);
	}
}
