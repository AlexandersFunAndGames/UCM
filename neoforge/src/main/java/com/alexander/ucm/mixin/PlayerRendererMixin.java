package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.alexander.ucm.neoforge.client.move.EmptyHands;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.IEventBus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererMixin {
	@Shadow
	protected abstract void setModelProperties(AbstractClientPlayer player);

	@Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/player/PlayerRenderer;setModelProperties(Lnet/minecraft/client/player/AbstractClientPlayer;)V", shift = At.Shift.AFTER))
	private void ucm$armsOnly(AbstractClientPlayer player, float yaw, float partialTick, PoseStack pose,
		MultiBufferSource buffers, int light, CallbackInfo ci) {
		if (player != FirstPerson.drawing) return;
		PlayerModel<AbstractClientPlayer> model = ((PlayerRenderer) (Object) this).getModel();
		model.head.visible = false;
		model.hat.visible = false;
		model.body.visible = false;
		model.jacket.visible = false;
		model.rightLeg.visible = false;
		model.leftLeg.visible = false;
		model.rightPants.visible = false;
		model.leftPants.visible = false;
		FirstPerson.pickArms(player, partialTick);
		if (!FirstPerson.showsArm(HumanoidArm.RIGHT)) {
			model.rightArm.visible = false;
			model.rightSleeve.visible = false;
		}
		if (!FirstPerson.showsArm(HumanoidArm.LEFT)) {
			model.leftArm.visible = false;
			model.leftSleeve.visible = false;
		}
	}

	@ModifyExpressionValue(method = "getArmPose", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/player/AbstractClientPlayer;getItemInHand(Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/item/ItemStack;"))
	private static ItemStack ucm$emptyHand(ItemStack stack, AbstractClientPlayer player, InteractionHand hand) {
		return (hand == InteractionHand.MAIN_HAND ? EmptyHands.has(player) : EmptyHands.off(player)) ? ItemStack.EMPTY : stack;
	}

	@ModifyExpressionValue(method = "setModelProperties", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/player/AbstractClientPlayer;getOffhandItem()Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack ucm$emptyOffHand(ItemStack stack, AbstractClientPlayer player) {
		return EmptyHands.off(player) ? ItemStack.EMPTY : stack;
	}

	@Inject(method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V", at = @At("RETURN"))
	private void ucm$followCamera(AbstractClientPlayer player, PoseStack pose, float bob, float bodyYaw, float partialTick,
		float scale, CallbackInfo ci) {
		if (player != FirstPerson.drawing) return;
		// pose is already scaled and the sneak offset sits under it
		float eyes = (float) (player.getEyeHeight() - ((PlayerRenderer) (Object) this).getRenderOffset(player, partialTick).y) / scale;
		pose.translate(0, eyes, 0);
		pose.mulPose(Axis.YP.rotationDegrees(bodyYaw - player.getViewYRot(partialTick)));
		pose.mulPose(Axis.XP.rotationDegrees(-player.getViewXRot(partialTick)));
		pose.translate(0, -eyes, 0);
	}

	@Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("RETURN"))
	private void ucm$restoreParts(AbstractClientPlayer player, float yaw, float partialTick, PoseStack pose,
		MultiBufferSource buffers, int light, CallbackInfo ci) {
		if (player == FirstPerson.drawing) setModelProperties(player);
	}

	// other mods draw player extras on these events (citadel's dev follower), not in the arms pass
	@WrapOperation(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At(value = "INVOKE", target = "Lnet/neoforged/bus/api/IEventBus;post(Lnet/neoforged/bus/api/Event;)Lnet/neoforged/bus/api/Event;"))
	private Event ucm$skipPlayerEvents(IEventBus bus, Event event, Operation<Event> original, AbstractClientPlayer player) {
		return player == FirstPerson.drawing ? event : original.call(bus, event);
	}
}
