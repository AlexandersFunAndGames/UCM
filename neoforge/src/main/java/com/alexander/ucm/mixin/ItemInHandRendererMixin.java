package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.alexander.ucm.neoforge.client.move.EmptyHands;
import com.alexander.ucm.neoforge.client.move.LocalAttacks;
import com.alexander.ucm.neoforge.client.move.LocalMoves;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
	@Shadow
	@Final
	private Minecraft minecraft;
	@Shadow
	private ItemStack mainHandItem;
	@Shadow
	private ItemStack offHandItem;
	@Shadow
	private float mainHandHeight;
	@Shadow
	private float oMainHandHeight;
	@Shadow
	private float offHandHeight;
	@Shadow
	private float oOffHandHeight;
	@Unique
	private boolean ucm$mainWaits;
	@Unique
	private boolean ucm$offWaits;
	@Unique
	private boolean ucm$thrown;
	@Unique
	private boolean ucm$up;
	@Unique
	private int ucm$strengthTicks;

	@ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getAttackStrengthScale(F)F"))
	private float ucm$keepUp(float strength) {
		int ticks = ((LivingEntityAccessor) minecraft.player).ucm$getAttackStrengthTicker();
		boolean model = LocalMoves.timeline() != null && LocalMoves.timeline().phase().model() || LocalAttacks.model();
		if (model && FirstPerson.on()) ucm$up = true;
		else if (strength == 1 || ticks <= ucm$strengthTicks) ucm$up = false;
		ucm$strengthTicks = ticks;
		return ucm$up ? 1 : strength;
	}

	@ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getOffhandItem()Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack ucm$emptyOffHand(ItemStack stack) {
		return EmptyHands.off(minecraft.player) ? ItemStack.EMPTY : stack;
	}

	@Inject(method = "renderHandsWithItems", at = @At("HEAD"))
	private void ucm$sampleHands(float partialTick, PoseStack pose, MultiBufferSource.BufferSource buffers, LocalPlayer player, int light, CallbackInfo ci) {
		FirstPerson.sample(player, partialTick, pose);
		if (LocalMoves.timeline() != null && EmptyHands.off(player)) offHandItem = ItemStack.EMPTY;
		boolean thrown = EmptyHands.has(player);
		boolean main = FirstPerson.waits(thrown ? ItemStack.EMPTY : mainHandItem), off = FirstPerson.waits(offHandItem);
		if (ucm$mainWaits && !main || ucm$thrown && !thrown) mainHandHeight = oMainHandHeight = 0;
		if (ucm$offWaits && !off) offHandHeight = oOffHandHeight = 0;
		ucm$thrown = thrown;
		ucm$mainWaits = main;
		ucm$offWaits = off;
	}

	@ModifyExpressionValue(method = "renderHandsWithItems", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;mainHandItem:Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack ucm$emptyHand(ItemStack stack) {
		return ucm$thrown ? ItemStack.EMPTY : stack;
	}

	@WrapOperation(method = "renderHandsWithItems", at = @At(value = "INVOKE",
		target = "Lnet/neoforged/neoforge/client/ClientHooks;renderSpecificFirstPersonHand(Lnet/minecraft/world/InteractionHand;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IFFFFLnet/minecraft/world/item/ItemStack;)Z"))
	private boolean ucm$handEvent(InteractionHand hand, PoseStack pose, MultiBufferSource buffers, int light, float partialTick, float pitch, float swing, float equip, ItemStack stack,
		Operation<Boolean> original) {
		boolean canceled = original.call(hand, pose, buffers, light, partialTick, pitch, swing, equip, stack);
		FirstPerson.handEvent(minecraft.player, hand, canceled);
		return canceled;
	}

	@WrapOperation(method = "renderHandsWithItems", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
	private void ucm$animateHand(ItemInHandRenderer renderer, AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand, float swing, ItemStack stack, float equip,
		PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> original) {
		if (FirstPerson.holder != null) stack = FirstPerson.holder.getItemInHand(hand);
		if (FirstPerson.waits(stack)) return;
		float body = FirstPerson.bodyShare();
		swing *= 1 - body;
		equip = stack.isEmpty() ? Math.max(equip, body) : equip * (1 - body);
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
		FirstPerson.blend(entity, stack, context, left, pose);
		original.call(renderer, entity, stack, context, left, pose, buffers, light);
	}
}
