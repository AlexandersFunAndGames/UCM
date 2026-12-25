package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.PackKeys;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Arrays;

@Mixin(Options.class)
public abstract class OptionsMixin {
	// pack keys live in ucm-keys.json, and a colon in a pack's key name would break options.txt
	@ModifyExpressionValue(method = "processOptionsForge", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Options;keyMappings:[Lnet/minecraft/client/KeyMapping;"))
	private KeyMapping[] ucm$withoutPackKeys(KeyMapping[] keys) {
		return Arrays.stream(keys).filter(key -> !PackKeys.CATEGORY.equals(key.getCategory())).toArray(KeyMapping[]::new);
	}
}
