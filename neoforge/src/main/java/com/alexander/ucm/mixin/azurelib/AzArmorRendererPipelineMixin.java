package com.alexander.ucm.mixin.azurelib;

import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.llamalad7.mixinextras.sugar.Local;
import mod.azure.azurelib.common.render.AzRendererPipelineContext;
import mod.azure.azurelib.common.render.armor.AzArmorRendererPipeline;
import mod.azure.azurelib.common.render.armor.bone.AzArmorBoneContext;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

// some armors build a new bone context on every call, so take the one preRender holds
// azurelib sets every bone again on the next render, nothing to restore
@Mixin(value = AzArmorRendererPipeline.class, remap = false)
public abstract class AzArmorRendererPipelineMixin {
	@Inject(method = "preRender(Lmod/azure/azurelib/common/render/AzRendererPipelineContext;Z)V", at = @At("TAIL"))
	private void ucm$armsOnly(AzRendererPipelineContext<UUID, ItemStack> context, boolean reRender, CallbackInfo ci,
							  @Local AzArmorBoneContext bones) {
		if (context.currentEntity() != FirstPerson.drawing) return;
		if (bones.body != null) bones.body.setHidden(true);
		if (bones.rightArm != null && !FirstPerson.showsArm(HumanoidArm.RIGHT)) bones.rightArm.setHidden(true);
		if (bones.leftArm != null && !FirstPerson.showsArm(HumanoidArm.LEFT)) bones.leftArm.setHidden(true);
	}
}
