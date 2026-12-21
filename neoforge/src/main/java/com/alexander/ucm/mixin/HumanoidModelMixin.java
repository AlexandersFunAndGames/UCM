package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {
	@WrapOperation(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/AnimationUtils;bobModelPart(Lnet/minecraft/client/model/geom/ModelPart;FF)V"))
	private void ucm$firstPersonBob(ModelPart part, float age, float side, Operation<Void> original, @Local(argsOnly = true) LivingEntity entity) {
		original.call(part, age, side * FirstPerson.idleBob(entity));
	}
}
