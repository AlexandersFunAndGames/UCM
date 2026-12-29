package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.EntityLooks;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin<T extends Entity> {
	// only the name tag and leash are drawn here, GeckoLib and AzureLib call it too
	@WrapMethod(method = "render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V")
	private void ucm$unscaled(T entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> original) {
		EntityLooks.Unscaled unscaled = EntityLooks.unscaled;
		if (unscaled == null || unscaled.entity() != entity) {
			original.call(entity, yaw, partialTick, pose, buffers, light);
			return;
		}
		pose.pushPose();
		pose.last().pose().set(unscaled.pose().pose());
		pose.last().normal().set(unscaled.pose().normal());
		original.call(entity, yaw, partialTick, pose, buffers, light);
		pose.popPose();
	}
}
