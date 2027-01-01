package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.EffectStage;
import com.alexander.ucm.neoforge.client.EntityGlows;
import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.alexander.ucm.neoforge.client.anim.SeeThrough;
import com.alexander.ucm.neoforge.client.move.EmptyHands;
import com.alexander.ucm.neoforge.client.move.LocalAttacks;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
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
	@Shadow
	protected abstract void renderPlayerArm(PoseStack pose, MultiBufferSource buffers, int light, float equip, float swing, HumanoidArm side);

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
		if (LocalAttacks.model() && FirstPerson.on()) ucm$up = true;
		else if (strength == 1 || ticks <= ucm$strengthTicks) ucm$up = false;
		ucm$strengthTicks = ticks;
		return ucm$up ? 1 : strength;
	}

	@ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getOffhandItem()Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack ucm$emptyOffHand(ItemStack stack) {
		return EmptyHands.off(minecraft.player) ? ItemStack.EMPTY : stack;
	}

	@WrapMethod(method = "renderHandsWithItems")
	private void ucm$drawingHands(float partialTick, PoseStack pose, MultiBufferSource.BufferSource buffers, LocalPlayer player,
		int light, Operation<Void> original) {
		EffectStage before = EffectStage.GAME.startDrawing();
		try {
			original.call(partialTick, pose, buffers, player, light);
		} finally {
			EffectStage.stopDrawing(before);
		}
	}

	@Inject(method = "renderHandsWithItems", at = @At("HEAD"))
	private void ucm$sampleHands(float partialTick, PoseStack pose, MultiBufferSource.BufferSource buffers, LocalPlayer player,
		int light, CallbackInfo ci) {
		FirstPerson.sample(player, partialTick, pose);
		// the off hand can still be lowering, the attack swing would bring it back up
		if (LocalAttacks.playing() && EmptyHands.off(player)) offHandItem = ItemStack.EMPTY;
		boolean thrown = EmptyHands.has(player);
		boolean main = FirstPerson.waits(thrown ? ItemStack.EMPTY : mainHandItem, player.getMainArm());
		boolean off = FirstPerson.waits(offHandItem, player.getMainArm().getOpposite());
		if (ucm$mainWaits && !main || ucm$thrown && !thrown) mainHandHeight = oMainHandHeight = 0;
		if (ucm$offWaits && !off) offHandHeight = oOffHandHeight = 0;
		ucm$thrown = thrown;
		ucm$mainWaits = main;
		ucm$offWaits = off;
	}

	// vanilla has just drawn the hands, the glows go over them
	@Inject(method = "renderHandsWithItems", at = @At("RETURN"))
	private void ucm$glows(float partialTick, PoseStack pose, MultiBufferSource.BufferSource buffers, LocalPlayer player,
		int light, CallbackInfo ci) {
		EntityGlows.flush();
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
		HumanoidArm side = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
		if (FirstPerson.waits(stack, side)) return;
		float body = FirstPerson.bodyShare();
		swing *= 1 - body;
		equip = stack.isEmpty() ? Math.max(equip, body) : equip * (1 - body);
		FirstPerson.Hand arm = FirstPerson.arm(side);
		if (arm == null && FirstPerson.item(side) == null) {
			original.call(renderer, player, partialTick, pitch, hand, swing, stack, equip, pose, buffers, light);
			return;
		}
		pose.pushPose();
		if (arm != null) arm.shoulder(pose, side);
		float weight = FirstPerson.weight();
		swing *= 1 - weight;
		equip *= 1 - weight;
		// vanilla never draws an empty off hand, it comes up and goes down with the fade
		if (arm != null && hand == InteractionHand.OFF_HAND && stack.isEmpty() && !(mainHandItem.getItem() instanceof MapItem) && !player.isInvisible() && !player.isScoping() && !FirstPerson.punchy())
			renderPlayerArm(pose, buffers, light, Math.max(equip, 1 - FirstPerson.offArmWeight()), swing, side);
		else original.call(renderer, player, partialTick, pitch, hand, swing, stack, equip, pose, buffers, light);
		pose.popPose();
	}

	@WrapOperation(method = "renderArmWithItem", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
	private void ucm$animateItem(ItemInHandRenderer renderer, LivingEntity entity, ItemStack stack, ItemDisplayContext context, boolean left, PoseStack pose, MultiBufferSource buffers, int light,
		Operation<Void> original) {
		FirstPerson.Hand item = FirstPerson.item(left ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
		// the item's grip is at 0 0 0 here, vanilla pops this pose right after
		if (item != null) item.transform(pose, 0, 0, 0);
		FirstPerson.blend(entity, stack, context, left, pose);
		EffectStage.GAME.anchors.item(entity, stack, context, left, pose);
		SeeThrough.item(entity, stack, context, left, pose);
		original.call(renderer, entity, stack, context, left, pose, buffers, light);
	}

	// the arm still has the angles it was drawn with
	@Inject(method = "renderPlayerArm", at = @At("RETURN"))
	private void ucm$fist(PoseStack pose, MultiBufferSource buffers, int light, float equip, float swing, HumanoidArm side, CallbackInfo ci) {
		var renderer = (PlayerRenderer) minecraft.getEntityRenderDispatcher().<AbstractClientPlayer>getRenderer(minecraft.player);
		pose.pushPose();
		renderer.getModel().translateToHand(side, pose);
		SeeThrough.arm(side, pose);
		if (EffectStage.GAME.anchors.wanted(minecraft.player)) EffectStage.GAME.anchors.fist(minecraft.player, side, pose);
		pose.popPose();
	}
}
