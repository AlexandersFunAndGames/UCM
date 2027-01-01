package com.alexander.ucm.mixin.box;

import com.alexander.ucm.neoforge.client.EffectStage;
import com.alexander.ucm.neoforge.client.anim.MobPose;
import com.mojang.blaze3d.vertex.PoseStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {
	"com.github.alexthe666.citadel.client.model.AdvancedModelBox", "com.github.alexthe666.citadel.client.model.basic.BasicModelPart",
	"com.github.L_Ender.lionfishapi.client.model.tools.AdvancedModelBox", "com.github.L_Ender.lionfishapi.client.model.tools.BasicModelPart",
	"com.ilexiconn.llibrary.client.model.tools.BasicModelRenderer"
}, remap = false)
public abstract class ModelBoxMixin {
	@Inject(method = {"translateAndRotate(Lcom/mojang/blaze3d/vertex/PoseStack;)V", "translateRotate(Lcom/mojang/blaze3d/vertex/PoseStack;)V"}, at = @At("HEAD"), require = 0)
	private void ucm$drawn(PoseStack pose, CallbackInfo ci) {
		MobPose.drawn(this, pose);
		EffectStage.drawing.anchors.box(this, pose);
	}
}
