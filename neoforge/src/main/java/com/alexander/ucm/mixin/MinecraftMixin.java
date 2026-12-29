package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.EntityLooks;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	@ModifyReturnValue(method = "shouldEntityAppearGlowing", at = @At("RETURN"))
	private boolean ucm$outline(boolean glowing, Entity entity) {
		return glowing || EntityLooks.outline(entity) != null;
	}
}
