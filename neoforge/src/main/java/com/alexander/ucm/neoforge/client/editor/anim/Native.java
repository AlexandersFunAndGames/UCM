package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animation.Original;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.GeckoJson;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.anim.MobInputs;
import com.alexander.ucm.neoforge.client.anim.RecordedAnimations;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonObject;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

record Native(@Nullable Clip clip, Component refused, Set<String> easings) {
	static Native open(Original original, @Nullable JsonObject json) {
		if (json == null) {
			String why = RecordedAnimations.failed(original) ? "ucm.animator.native.failed" : "ucm.animator.native.still";
			return new Native(null, Component.translatable(why), Set.of());
		}
		Set<String> easings = new TreeSet<>();
		JsonObject copy = GeckoJson.copy(json, original, easings);
		List<LoadError> errors = new ArrayList<>();
		String name = path(original);
		if (Animations.parse(original.file(), name, copy, errors, ClientAnimations.queries()) == null) {
			LoadError first = errors.getFirst();
			Constants.LOGGER.warn("Can't read {} of {}: {}: {}", original.animation(), original.file(), first.path(), first.message());
			return new Native(null, Component.translatable("ucm.animator.native.unreadable"), easings);
		}
		return new Native(new Clip(original.file(), name, copy), Component.empty(), easings);
	}

	static Component name(Original original) {
		return loops(original) ? Component.translatable("ucm.animator.native." + original.animation()) : Component.literal(original.animation());
	}

	static boolean loops(Original original) {
		return original.recorded() && (original.animation().equals(MobInputs.IDLE) || original.animation().equals(MobInputs.WALK));
	}

	static String path(Original original) {
		return Util.sanitizeName(original.animation(), ResourceLocation::validPathChar);
	}
}
