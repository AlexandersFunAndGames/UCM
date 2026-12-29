package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// setPartVisibility resets these before every piece, nothing to restore
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixin {
	@ModifyExpressionValue(method = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;FFFFFF)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/HumanoidArmorLayer;getArmorModelHook(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/client/model/HumanoidModel;)Lnet/minecraft/client/model/Model;"))
	private Model ucm$armsOnly(Model model, @Local(argsOnly = true) LivingEntity entity) {
		if (entity == FirstPerson.drawing && model instanceof HumanoidModel<?> humanoid) {
			humanoid.head.visible = false;
			humanoid.hat.visible = false;
			humanoid.body.visible = false;
			humanoid.rightLeg.visible = false;
			humanoid.leftLeg.visible = false;
			if (!FirstPerson.showsArm(HumanoidArm.RIGHT)) humanoid.rightArm.visible = false;
			if (!FirstPerson.showsArm(HumanoidArm.LEFT)) humanoid.leftArm.visible = false;
		}
		return model;
	}
}
