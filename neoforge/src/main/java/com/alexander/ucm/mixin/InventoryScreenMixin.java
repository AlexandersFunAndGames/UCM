package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.anim.ModelAnimator;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin {
	// the inventory preview fakes pitch from the mouse, an attack lean would follow the mouse
	@Inject(method = "renderEntityInInventory", at = @At("HEAD"))
	private static void ucm$previewStart(GuiGraphics graphics, float x, float y, float scale, Vector3f translation,
		Quaternionf pose, Quaternionf camera, LivingEntity entity, CallbackInfo ci) {
		ModelAnimator.preview = true;
	}

	@Inject(method = "renderEntityInInventory", at = @At("RETURN"))
	private static void ucm$previewEnd(GuiGraphics graphics, float x, float y, float scale, Vector3f translation,
		Quaternionf pose, Quaternionf camera, LivingEntity entity, CallbackInfo ci) {
		ModelAnimator.preview = false;
	}
}
