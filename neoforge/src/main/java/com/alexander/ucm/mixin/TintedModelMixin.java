package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.anim.ModelAnimator;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.HierarchicalModel;
import org.spongepowered.asm.mixin.Mixin;

// colored layers (horse armor, charged creepers) use this overload and skip the one in Model
@Mixin({AgeableListModel.class, HierarchicalModel.class})
public abstract class TintedModelMixin {
	@WrapMethod(method = "renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V")
	private void ucm$followMob(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color, Operation<Void> original) {
		boolean copy = ModelAnimator.beginCopy(this);
		try {
			original.call(pose, buffer, light, overlay, color);
		} finally {
			if (copy) ModelAnimator.endCopy(this);
		}
	}
}
