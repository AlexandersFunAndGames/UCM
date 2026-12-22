package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.anim.Bone;
import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.alexander.ucm.neoforge.client.anim.MobPose;
import com.alexander.ucm.neoforge.client.anim.ModelAnimator;
import com.alexander.ucm.neoforge.client.anim.RecordedCopies;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.ParrotOnShoulderLayer;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.IEventBus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity, M extends EntityModel<T>> {
	@Shadow
	protected M model;

	@Shadow
	@Final
	protected List<RenderLayer<T, M>> layers;

	@Unique
	private List<Bone> ucm$posed;

	// a layer can render another mob in the middle of this one
	@WrapMethod(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V")
	private void ucm$follow(T entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> original) {
		Object outer = ModelAnimator.follow(null);
		boolean armsOut = ModelAnimator.armsOut(false);
		try {
			original.call(entity, yaw, partialTick, pose, buffers, light);
		} finally {
			ModelAnimator.follow(outer);
			ModelAnimator.armsOut(armsOut);
		}
	}

	// the first person pass already turns the whole model with the camera
	@ModifyArg(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V"), index = 4)
	private float ucm$firstPersonHeadYaw(Entity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch) {
		return entity == FirstPerson.drawing ? 0 : headYaw;
	}

	@ModifyArg(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V"), index = 5)
	private float ucm$firstPersonHeadPitch(Entity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch) {
		return entity == FirstPerson.drawing ? 0 : headPitch;
	}

	// a nested render keeps the mod's own posing, the outer one already has the bones
	@WrapWithCondition(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;prepareMobModel(Lnet/minecraft/world/entity/Entity;FFF)V"))
	private boolean ucm$prepareCopied(EntityModel<T> model, Entity entity, float limbSwing, float limbSwingAmount, float partialTick) {
		return ucm$posed != null || !RecordedCopies.prepareMobModel(model, (T) entity, limbSwing, limbSwingAmount, partialTick);
	}

	@WrapWithCondition(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V"))
	private boolean ucm$setupCopied(EntityModel<T> model, Entity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch,
		@Local(argsOnly = true, ordinal = 1) float partialTick) {
		return ucm$posed != null || !RecordedCopies.setupAnim(model, (T) entity, limbSwing, limbSwingAmount, age, headYaw, headPitch, partialTick);
	}

	@Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V", shift = At.Shift.AFTER))
	private void ucm$animate(T entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
		ModelAnimator.skipParts();
		// a nested render of this renderer would lose the outer pose's restore
		if (ucm$posed != null) return;
		ucm$posed = ModelAnimator.apply(model, entity, partialTick);
		if (ucm$posed != null) ModelAnimator.follow(model);
		MobPose.posed(model, entity, pose, layers);
	}

	@Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("TAIL"))
	private void ucm$restore(T entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
		ModelAnimator.restore(ucm$posed);
		ucm$posed = null;
	}

	@WrapWithCondition(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/Entity;FFFFFF)V"))
	private boolean ucm$firstPersonLayer(RenderLayer<?, ?> layer, PoseStack pose, MultiBufferSource buffers, int light, Entity entity,
		float limbSwing, float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch) {
		return entity != FirstPerson.drawing || layer instanceof PlayerItemInHandLayer || layer instanceof HumanoidArmorLayer;
	}

	@WrapOperation(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/Entity;FFFFFF)V"))
	private void ucm$leanLayer(RenderLayer<?, ?> layer, PoseStack pose, MultiBufferSource buffers, int light, Entity entity,
		float limbSwing, float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch, Operation<Void> original) {
		if (ucm$posed == null || !(layer instanceof CapeLayer || layer instanceof ElytraLayer || layer instanceof ParrotOnShoulderLayer)) {
			original.call(layer, pose, buffers, light, entity, limbSwing, limbSwingAmount, partialTick, age, headYaw, headPitch);
			return;
		}
		pose.pushPose();
		ModelAnimator.followLean(pose, entity);
		original.call(layer, pose, buffers, light, entity, limbSwing, limbSwingAmount, partialTick, age, headYaw, headPitch);
		pose.popPose();
	}

	@WrapOperation(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/Entity;FFFFFF)V"))
	private void ucm$showItem(RenderLayer<?, ?> layer, PoseStack pose, MultiBufferSource buffers, int light, Entity entity,
		float limbSwing, float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch, Operation<Void> original) {
		if (layer instanceof ItemInHandLayer) ModelAnimator.beginItem(entity);
		original.call(layer, pose, buffers, light, entity, limbSwing, limbSwingAmount, partialTick, age, headYaw, headPitch);
		ModelAnimator.endItem();
	}

	@WrapOperation(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At(value = "INVOKE", target = "Lnet/neoforged/bus/api/IEventBus;post(Lnet/neoforged/bus/api/Event;)Lnet/neoforged/bus/api/Event;"))
	private Event ucm$skipLivingEvents(IEventBus bus, Event event, Operation<Event> original, T entity) {
		return entity == FirstPerson.drawing ? event : original.call(bus, event);
	}
}
