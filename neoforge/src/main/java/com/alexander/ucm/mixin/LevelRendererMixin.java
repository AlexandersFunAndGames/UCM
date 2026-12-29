package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.PoseHold;
import com.alexander.ucm.neoforge.client.Trails;
import com.alexander.ucm.neoforge.client.anim.AnchorPoints;
import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.alexander.ucm.neoforge.client.anim.SeeThrough;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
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
		AnchorPoints.begin(entity);
		boolean own = entity == Minecraft.getInstance().player && FirstPerson.on();
		if (own) FirstPerson.drawing = entity;
		// a trail needs the layer too, to know where your body is
		boolean layer = own && !FirstPerson.punchy() && (SeeThrough.on() || Trails.anyInHand() && !SeeThrough.shaders());
		try {
			original.call(renderer, entity, x, y, z, partialTick, pose, layer ? SeeThrough.begin(buffers) : buffers);
			if (layer) SeeThrough.end();
		} finally {
			if (own) FirstPerson.drawing = null;
			AnchorPoints.end();
		}
	}

	// shader packs draw their shadows through this method too
	@WrapMethod(method = "renderEntity")
	private void ucm$hold(Entity entity, double x, double y, double z, float partialTick, PoseStack pose, MultiBufferSource buffers, Operation<Void> original) {
		PoseHold hold = PoseHold.of(entity, partialTick);
		if (hold == null) {
			original.call(entity, x, y, z, partialTick, pose, buffers);
			return;
		}
		Vec3 offset = hold.offset(entity.level().getGameTime() + (double) partialTick);
		PoseHold.Pose real = hold.swapIn(entity);
		try {
			original.call(entity, x + offset.x, y + offset.y, z + offset.z, hold.partialTick(), pose, buffers);
		} finally {
			real.put(entity);
		}
	}
}
