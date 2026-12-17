package com.alexander.ucm.mixin.azurelib;

import com.alexander.ucm.neoforge.client.anim.Bone;
import com.alexander.ucm.neoforge.client.anim.ModelAnimator;
import mod.azure.azurelib.common.render.AzRendererPipelineContext;
import mod.azure.azurelib.common.render.entity.AzEntityModelRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.UUID;

// azurelib poses a per mob model copy, restore only right before its next animation
@Mixin(value = AzEntityModelRenderer.class, remap = false)
public abstract class AzEntityModelRendererMixin<T extends Entity> {
	@Unique
	private List<Bone> ucm$posed;

	@Inject(method = "render(Lmod/azure/azurelib/common/render/AzRendererPipelineContext;Z)V",
		at = @At(value = "INVOKE", target = "Lmod/azure/azurelib/common/render/entity/AzEntityModelRenderer;handleAnimation(Lmod/azure/azurelib/common/animation/AzAnimator;Ljava/lang/Object;F)V"))
	private void ucm$restore(AzRendererPipelineContext<UUID, T> context, boolean reRender, CallbackInfo ci) {
		// layers that rerender with their own baked model animate a throwaway copy
		if (reRender) return;
		ModelAnimator.restore(ucm$posed);
		ucm$posed = null;
	}

	@Inject(method = "render(Lmod/azure/azurelib/common/render/AzRendererPipelineContext;Z)V",
		at = @At(value = "INVOKE", target = "Lmod/azure/azurelib/common/render/entity/AzEntityModelRenderer;handleAnimation(Lmod/azure/azurelib/common/animation/AzAnimator;Ljava/lang/Object;F)V", shift = At.Shift.AFTER))
	private void ucm$animate(AzRendererPipelineContext<UUID, T> context, boolean reRender, CallbackInfo ci) {
		if (reRender) return;
		ModelAnimator.skipParts();
		ucm$posed = ModelAnimator.apply(context.bakedModel(), context.animatable(), context.partialTick());
	}
}
