package com.alexander.ucm.mixin.emf;

import com.alexander.ucm.neoforge.client.anim.BakedPart;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import traben.entity_model_features.models.parts.EMFModelPart;

// never calls ModelPart's render, so ModelPartMixin doesn't run for these
@Mixin(value = EMFModelPart.class, remap = false)
public abstract class EMFModelPartMixin {
	@Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V", at = @At("HEAD"))
	private void ucm$before(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color, CallbackInfo ci) {
		((BakedPart) this).ucm$pose(pose);
	}

	// RETURN and not TAIL, the normal draw returns early
	@Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V", at = @At("RETURN"))
	private void ucm$after(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color, CallbackInfo ci) {
		((BakedPart) this).ucm$unpose();
	}
}
