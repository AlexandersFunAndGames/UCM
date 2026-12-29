package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.EntityGlows;
import com.alexander.ucm.neoforge.client.HitFlash;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

import javax.annotation.Nullable;

@Mixin(ItemRenderer.class)
public abstract class ItemRendererMixin {
	@WrapMethod(method = "render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/client/resources/model/BakedModel;)V")
	private void ucm$untinted(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose, MultiBufferSource buffers, int light,
		int overlay, BakedModel model, Operation<Void> original) {
		boolean outer = HitFlash.drawingItem;
		HitFlash.drawingItem = true;
		try {
			original.call(stack, context, leftHand, pose, buffers, light, overlay, model);
		} finally {
			HitFlash.drawingItem = outer;
		}
	}

	// every hand that holds something for an entity goes through here, GeckoLib's too
	@WrapMethod(method = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V")
	private void ucm$glow(@Nullable LivingEntity entity, ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose, MultiBufferSource buffers,
		@Nullable Level level, int light, int overlay, int seed, Operation<Void> original) {
		original.call(entity, stack, context, leftHand, pose, EntityGlows.itemGlow(entity, context, leftHand, pose, buffers), level, light, overlay, seed);
	}
}
