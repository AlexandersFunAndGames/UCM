package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.PostEffects;
import com.alexander.ucm.neoforge.client.Trails;
import com.alexander.ucm.neoforge.client.anim.AnchorPoints;
import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.alexander.ucm.neoforge.client.anim.PunchyCompat;
import com.alexander.ucm.neoforge.client.anim.SeeThrough;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@WrapOperation(method = "renderItemInHand",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/player/LocalPlayer;I)V"))
	private void ucm$seeThroughHands(ItemInHandRenderer renderer, float partialTick, PoseStack pose,
		MultiBufferSource.BufferSource buffers, LocalPlayer player, int light, Operation<Void> original) {
		if (FirstPerson.punchy()) PunchyCompat.seeThrough(() -> original.call(renderer, partialTick, pose, buffers, player, light), buffers);
		else if (SeeThrough.on() && FirstPerson.handsWeight() > 0) {
			// no first person item uses the sheets begin() would swap on fabulous
			SeeThrough.begin(buffers);
			original.call(renderer, partialTick, pose, buffers, player, light);
			SeeThrough.endHands();
		} else original.call(renderer, partialTick, pose, buffers, player, light);
	}

	// also runs with the gui hidden, the first person body still draws then
	@Inject(method = "renderItemInHand", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4fStack;popMatrix()Lorg/joml/Matrix4fStack;"))
	private void ucm$handsDrawn(Camera camera, float partialTick, Matrix4f view, CallbackInfo ci) {
		AnchorPoints.handsDrawn();
		Trails.hands();
	}

	// world, hand and outlines are drawn, the hud is not. vanilla binds the main target again right after
	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;bindWrite(Z)V"))
	private void ucm$postLooks(DeltaTracker delta, boolean renderLevel, CallbackInfo ci) {
		PostEffects.draw(delta);
	}
}
