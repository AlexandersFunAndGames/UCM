package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

// geckolib draws its armor from inside its own wrap, lower priority puts ours outside it
@Mixin(value = HumanoidArmorLayer.class, priority = 900)
public abstract class HumanoidArmorLayerMixin {
	@WrapWithCondition(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/HumanoidArmorLayer;renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;FFFFFF)V"))
	private boolean ucm$chestOnly(HumanoidArmorLayer<?, ?, ?> layer, PoseStack pose, MultiBufferSource buffers, LivingEntity entity, EquipmentSlot slot, int light,
								  HumanoidModel<?> model, float limbSwing, float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch) {
		return entity != FirstPerson.drawing || slot == EquipmentSlot.CHEST;
	}

	@Inject(method = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;FFFFFF)V",
		at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/client/extensions/common/IClientItemExtensions;setupModelAnimations(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/client/model/Model;FFFFFF)V"),
		cancellable = true)
	private void ucm$armsOnly(CallbackInfo ci, @Local Model model, @Local(argsOnly = true) LivingEntity entity,
							  @Share("hidden") LocalRef<List<ModelPart>> hidden) {
		if (entity != FirstPerson.drawing) return;
		if (model instanceof HumanoidModel<?> humanoid) {
			// not every custom model copies what setPartVisibility hid
			List<ModelPart> parts = new ArrayList<>(List.of(humanoid.head, humanoid.hat, humanoid.body, humanoid.rightLeg, humanoid.leftLeg));
			if (!FirstPerson.showsArm(HumanoidArm.RIGHT)) parts.add(humanoid.rightArm);
			if (!FirstPerson.showsArm(HumanoidArm.LEFT)) parts.add(humanoid.leftArm);
			parts.removeIf(part -> !part.visible);
			parts.forEach(part -> part.visible = false);
			hidden.set(parts);
		} else {
			// no parts to hide, so no sleeves either
			ci.cancel();
		}
	}

	// some custom models are shared and never reset, third person would stay hidden
	@Inject(method = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;FFFFFF)V",
		at = @At("RETURN"))
	private void ucm$showAgain(CallbackInfo ci, @Share("hidden") LocalRef<List<ModelPart>> hidden) {
		if (hidden.get() != null) hidden.get().forEach(part -> part.visible = true);
	}
}
