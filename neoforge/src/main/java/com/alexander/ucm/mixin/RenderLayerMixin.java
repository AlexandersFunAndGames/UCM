package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.anim.Bone;
import com.alexander.ucm.neoforge.client.anim.ModelAnimator;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(RenderLayer.class)
public abstract class RenderLayerMixin {
	@Unique
	private static List<Bone> ucm$posed;

	@Inject(method = "coloredCutoutModelCopyLayerRender",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V", shift = At.Shift.AFTER))
	private static <T extends LivingEntity> void ucm$animate(EntityModel<T> parent, EntityModel<T> model, ResourceLocation texture, PoseStack pose, MultiBufferSource buffers, int light, T entity,
		float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch, float partialTick, int color, CallbackInfo ci) {
		ucm$posed = ModelAnimator.apply(model, entity, partialTick);
	}

	@Inject(method = "coloredCutoutModelCopyLayerRender", at = @At("TAIL"))
	private static <T extends LivingEntity> void ucm$restore(EntityModel<T> parent, EntityModel<T> model, ResourceLocation texture, PoseStack pose, MultiBufferSource buffers, int light, T entity,
		float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch, float partialTick, int color, CallbackInfo ci) {
		ModelAnimator.restore(ucm$posed);
		ucm$posed = null;
	}
}
