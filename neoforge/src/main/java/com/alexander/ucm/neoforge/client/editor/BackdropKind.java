package com.alexander.ucm.neoforge.client.editor;

import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.TranslatableEnum;

import java.util.Locale;

// the client config loads this class, no LDLib2 types here
public enum BackdropKind implements TranslatableEnum {
	HILLS, FLAT, NONE;

	@Override
	public Component getTranslatedName() {
		return Component.translatable("ucm.animator.backdrop." + name().toLowerCase(Locale.ROOT));
	}
}
