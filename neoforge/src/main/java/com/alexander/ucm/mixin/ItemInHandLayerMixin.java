package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.alexander.ucm.neoforge.client.anim.MobPose;
import com.alexander.ucm.neoforge.client.anim.ModelAnimator;
import com.alexander.ucm.neoforge.client.anim.SeeThrough;
import com.alexander.ucm.neoforge.client.move.EmptyHands;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin {
	@Unique
	private static final FirstPerson.Hand ucm$right = new FirstPerson.Hand(), ucm$left = new FirstPerson.Hand();
	@Unique
	private static final Map<String, FirstPerson.Hand> ucm$items = Map.of("right_item", ucm$right, "left_item", ucm$left);

	@Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V", at = @At("HEAD"))
	private void ucm$sampleItems(PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity, float limbSwing, float limbSwingAmount, float partialTick, float age,
		float headYaw, float headPitch, CallbackInfo ci) {
		ModelAnimator.hands(entity, partialTick, ucm$items, p -> FirstPerson.body(p, entity));
		if (entity != FirstPerson.drawing) return;
		ArmedModel model = (ArmedModel) ((ItemInHandLayer<?, ?>) (Object) this).getParentModel();
		SeeThrough.arms(pose, model);
		FirstPerson.posed(model, pose, ucm$right, ucm$left);
	}

	@ModifyExpressionValue(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/entity/LivingEntity;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack ucm$emptyHand(ItemStack stack, @Local(argsOnly = true) LivingEntity entity) {
		return EmptyHands.has(entity) ? ItemStack.EMPTY : stack;
	}

	@ModifyExpressionValue(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/entity/LivingEntity;getOffhandItem()Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack ucm$emptyOffHand(ItemStack stack, @Local(argsOnly = true) LivingEntity entity) {
		return EmptyHands.off(entity) ? ItemStack.EMPTY : stack;
	}

	@WrapOperation(method = "renderArmWithItem", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/model/ArmedModel;translateToHand(Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;)V"))
	private void ucm$animateItem(ArmedModel model, HumanoidArm side, PoseStack pose, Operation<Void> original,
		@Local(argsOnly = true) LivingEntity entity, @Local(argsOnly = true) ItemStack stack) {
		original.call(model, side, pose);
		FirstPerson.Hand item = side == HumanoidArm.RIGHT ? ucm$right : ucm$left;
		MobPose.held(entity, stack, side, pose, item);
		if (item.posed()) item.grip(pose, side);
	}

	@WrapWithCondition(method = "renderArmWithItem", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
	private boolean ucm$bodyHolds(ItemInHandRenderer renderer, LivingEntity entity, ItemStack stack, ItemDisplayContext context, boolean left,
		PoseStack pose, MultiBufferSource buffers, int light) {
		if (entity != FirstPerson.drawing || entity != Minecraft.getInstance().player) return true;
		if (!FirstPerson.holds(stack, left, pose)) return false;
		SeeThrough.item(entity, stack, context, left, pose);
		return true;
	}
}
