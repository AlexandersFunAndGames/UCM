package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
	@Shadow
	private float mainHandHeight;
	@Shadow
	private float oMainHandHeight;
	@Shadow
	private float offHandHeight;
	@Shadow
	private float oOffHandHeight;
	@Unique
	private boolean ucm$model;

	@Inject(method = "renderHandsWithItems", at = @At("HEAD"))
	private void ucm$sampleHands(float partialTick, PoseStack pose, MultiBufferSource.BufferSource buffers, LocalPlayer player, int light, CallbackInfo ci) {
		FirstPerson.sample(player, partialTick);
		boolean model = FirstPerson.on();
		if (ucm$model && !model) {
			mainHandHeight = 0;
			oMainHandHeight = 0;
			offHandHeight = 0;
			oOffHandHeight = 0;
		}
		ucm$model = model;
	}

	@WrapOperation(method = "renderHandsWithItems", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
	private void ucm$animateHand(ItemInHandRenderer renderer, AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand, float swing, ItemStack stack, float equip,
		PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> original) {
		if (FirstPerson.held != null && hand == InteractionHand.MAIN_HAND) stack = FirstPerson.held;
		HumanoidArm side = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
		FirstPerson.Hand arm = FirstPerson.arm(side);
		if (arm == null && FirstPerson.item(side) == null) {
			original.call(renderer, player, partialTick, pitch, hand, swing, stack, equip, pose, buffers, light);
			return;
		}
		pose.pushPose();
		if (arm != null) arm.shoulder(pose, side);
		original.call(renderer, player, partialTick, pitch, hand, swing * (1 - FirstPerson.weight()), stack, equip * (1 - FirstPerson.weight()), pose, buffers, light);
		pose.popPose();
	}

	@WrapOperation(method = "renderArmWithItem", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
	private void ucm$animateItem(ItemInHandRenderer renderer, LivingEntity entity, ItemStack stack, ItemDisplayContext context, boolean left, PoseStack pose, MultiBufferSource buffers, int light,
		Operation<Void> original) {
		FirstPerson.Hand item = FirstPerson.item(left ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
		if (item != null) item.transform(pose, 0, 0, 0);
		original.call(renderer, entity, stack, context, left, pose, buffers, light);
	}
}
