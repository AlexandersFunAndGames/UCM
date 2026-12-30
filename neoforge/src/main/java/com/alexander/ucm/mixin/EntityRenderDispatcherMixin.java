package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.Afterimages;
import com.alexander.ucm.neoforge.client.EntityGlows;
import com.alexander.ucm.neoforge.client.EntityLooks;
import com.alexander.ucm.neoforge.client.EntityOverlays;
import com.alexander.ucm.neoforge.client.HitFlash;
import com.alexander.ucm.neoforge.client.anim.AnchorPoints;
import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.alexander.ucm.neoforge.client.anim.ModelAnimator;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
	@WrapOperation(method = "render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
	private <E extends Entity> void ucm$animate(EntityRenderer<? super E> renderer, E entity, float yaw, float partialTick,
		PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> original) {
		AnchorPoints.origin(entity, pose);
		ModelAnimator.Draw outer = ModelAnimator.beginDraw(entity, partialTick);
		// your own first person body stays its size
		float size = entity == FirstPerson.drawing ? 1 : EntityLooks.size(entity);
		EntityLooks.Unscaled around = EntityLooks.unscaled;
		if (size != 1) {
			EntityLooks.unscaled = new EntityLooks.Unscaled(entity, pose.last().copy());
			// the render offset moved the pose off the feet
			Vec3 offset = renderer.getRenderOffset(entity, partialTick);
			pose.pushPose();
			pose.translate(-offset.x, -offset.y, -offset.z);
			pose.scale(size, size, size);
			pose.translate(offset.x, offset.y, offset.z);
		}
		try {
			original.call(renderer, entity, yaw, partialTick, pose, Afterimages.capture(entity, partialTick, EntityGlows.aura(entity, HitFlash.tint(entity, EntityOverlays.wrap(entity, buffers)))), light);
		} finally {
			if (size != 1) {
				pose.popPose();
				EntityLooks.unscaled = around;
			}
			ModelAnimator.endDraw(outer);
		}
	}

	@WrapWithCondition(method = "render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;renderFlame(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/Entity;Lorg/joml/Quaternionf;)V"))
	private boolean ucm$flame(EntityRenderDispatcher dispatcher, PoseStack pose, MultiBufferSource buffers, Entity entity, Quaternionf rotation) {
		return entity != FirstPerson.drawing;
	}

	@WrapWithCondition(method = "render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;renderShadow(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/Entity;FFLnet/minecraft/world/level/LevelReader;F)V"))
	private boolean ucm$shadow(PoseStack pose, MultiBufferSource buffers, Entity entity, float strength,
		float partialTick, LevelReader level, float radius) {
		return entity != FirstPerson.drawing;
	}

	@WrapWithCondition(method = "render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;renderHitbox(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/entity/Entity;FFFF)V"))
	private boolean ucm$hitbox(PoseStack pose, VertexConsumer lines, Entity entity, float partialTick, float red, float green, float blue) {
		return entity != FirstPerson.drawing;
	}
}
