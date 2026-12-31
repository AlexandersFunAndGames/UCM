package com.alexander.ucm.editor.model;

import com.alexander.ucm.Constants;
import com.alexander.ucm.platform.PlatformHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public record Completion(String name, String insert, Component label, String type, boolean required, @Nullable String fallback, @Nullable Component desc) {
	// 0 is the first name itself, 1 starts with it, 2 the names have every word, 3 needs the description too, 4 is no match
	public static int rank(String typed, String desc, String... names) {
		List<String> lower = Arrays.stream(names).map(name -> name.toLowerCase(Locale.ROOT)).toList();
		if (lower.getFirst().equals(typed)) return 0;
		if (lower.stream().anyMatch(name -> name.startsWith(typed))) return 1;
		List<String> words = Arrays.asList(typed.split(" "));
		if (words.stream().allMatch(word -> lower.stream().anyMatch(name -> name.contains(word)))) return 2;
		String described = desc.toLowerCase(Locale.ROOT);
		return words.stream().allMatch(word -> described.contains(word) || lower.stream().anyMatch(name -> name.contains(word))) ? 3 : 4;
	}

	// null for UCM's own
	@Nullable
	public static Component from(ResourceLocation id) {
		if (id.getNamespace().equals(Constants.MOD_ID)) return null;
		return Component.translatable("ucm.editor.from_mod", PlatformHelper.getInstance().modName(id.getNamespace())).withStyle(ChatFormatting.GRAY);
	}
}
