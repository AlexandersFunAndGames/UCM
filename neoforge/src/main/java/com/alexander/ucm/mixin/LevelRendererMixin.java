package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.alexander.ucm.neoforge.client.anim.SeeThrough;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
	// the only isDetached call in renderLevel is the camera entity check, this draws your body
	@ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;isDetached()Z"))
	private boolean ucm$drawCameraPlayer(boolean detached) {
		return detached || FirstPerson.on();
	}

	@WrapOperation(method = "renderLevel",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderEntity(Lnet/minecraft/world/entity/Entity;DDDFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;)V"))
	private void ucm$firstPerson(LevelRenderer renderer, Entity entity, double x, double y, double z, float partialTick, PoseStack pose,
		MultiBufferSource buffers, Operation<Void> original) {
		if (entity != Minecraft.getInstance().player || !FirstPerson.on()) {
			original.call(renderer, entity, x, y, z, partialTick, pose, buffers);
			return;
		}
		FirstPerson.drawing = entity;
		boolean layer = SeeThrough.on() && !FirstPerson.punchy();
		try {
			original.call(renderer, entity, x, y, z, partialTick, pose, layer ? SeeThrough.begin(buffers) : buffers);
			if (layer) SeeThrough.end();
		} finally {
			FirstPerson.drawing = null;
		}
	}
}
