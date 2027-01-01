package com.alexander.ucm.neoforge.client.move;

import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.TranslatableEnum;

import java.util.Locale;

public enum AttackTooltips implements TranslatableEnum {
	ONE, ALL, OFF;

	@Override
	public Component getTranslatedName() {
		return Component.translatable("ucm.configuration.attack_tooltips." + name().toLowerCase(Locale.ROOT));
	}
}
