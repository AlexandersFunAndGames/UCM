package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
	@ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;isDetached()Z"))
	private boolean ucm$drawCameraPlayer(boolean detached) {
		return detached || FirstPerson.on();
	}

	@WrapOperation(method = "renderLevel",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderEntity(Lnet/minecraft/world/entity/Entity;DDDFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;)V"))
	private void ucm$firstPerson(LevelRenderer renderer, Entity entity, double x, double y, double z, float partialTick, PoseStack pose, MultiBufferSource buffers, Operation<Void> original) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (entity != player || !FirstPerson.on()) {
			original.call(renderer, entity, x, y, z, partialTick, pose, buffers);
			return;
		}
		float body = player.yBodyRot;
		float bodyO = player.yBodyRotO;
		player.yBodyRot = player.yHeadRot;
		player.yBodyRotO = player.yHeadRotO;
		FirstPerson.drawing = player;
		try {
			original.call(renderer, entity, x, y, z, partialTick, pose, buffers);
		} finally {
			FirstPerson.drawing = null;
			player.yBodyRot = body;
			player.yBodyRotO = bodyO;
		}
	}
}
