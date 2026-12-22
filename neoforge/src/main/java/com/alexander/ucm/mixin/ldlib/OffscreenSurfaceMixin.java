package com.alexander.ucm.mixin.ldlib;

import com.alexander.ucm.neoforge.client.editor.OwnWindow;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.OffscreenSurface;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = OffscreenSurface.class, remap = false)
public abstract class OffscreenSurfaceMixin {
	@Shadow
	private long windowHandle;

	@ModifyReturnValue(method = "guiScale", at = @At("RETURN"))
	private double ucm$editorScale(double scale) {
		return OwnWindow.scale(windowHandle, scale);
	}
}
