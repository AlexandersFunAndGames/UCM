package com.alexander.ucm.mixin.irons_artifice;

import com.alexander.ucm.neoforge.compat.irons_artifice.GunModels;
import io.redspace.irons_artifice.client.gun.GunGeoModel;
import io.redspace.irons_artifice.item.GunItem;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import software.bernie.geckolib.animation.AnimationState;

@Mixin(value = GunGeoModel.class, remap = false)
public abstract class GunGeoModelMixin {
	// Artifice poses the magazine and hammer itself until a reload is far enough
	@Inject(method = "captureAnimationData", at = @At("TAIL"))
	private void ucm$letGoOfBones(GunItem gun, long instance, ItemStack stack, AnimationState<GunItem> state, CallbackInfo ci) {
		if (GunModels.reloads(gun, instance)) state.setData(GunItem.RELOAD_PROGRESS_SECONDS_TICKET, Double.MAX_VALUE);
	}
}
