package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.HitFlash;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RenderType.class)
public abstract class RenderTypeMixin {
	@Inject(method = "createArmorCutoutNoCull", at = @At("RETURN"))
	private static void ucm$rememberArmor(String name, ResourceLocation texture, boolean equalDepth, CallbackInfoReturnable<RenderType> cir) {
		// trims only draw on equal depth, those stay as they are
		if (!equalDepth) HitFlash.ARMOR.put(cir.getReturnValue(), texture);
	}
}
