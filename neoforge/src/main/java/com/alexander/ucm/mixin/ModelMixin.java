package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.anim.ModelAnimator;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.Model;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Model.class)
public abstract class ModelMixin {
	@WrapMethod(method = "renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V")
	private void ucm$followMob(PoseStack pose, VertexConsumer buffer, int light, int overlay, Operation<Void> original) {
		boolean copy = ModelAnimator.beginCopy(this);
		try {
			original.call(pose, buffer, light, overlay);
		} finally {
			if (copy) ModelAnimator.endCopy(this);
		}
	}
}
