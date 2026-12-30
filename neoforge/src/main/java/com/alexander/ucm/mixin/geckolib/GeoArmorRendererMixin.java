package com.alexander.ucm.mixin.geckolib;

import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoArmorRenderer;

// geckolib sets every bone again on the next render, nothing to restore
@Mixin(value = GeoArmorRenderer.class, remap = false)
public abstract class GeoArmorRendererMixin {
	@Shadow
	protected Entity currentEntity;
	@Shadow
	protected GeoBone body;
	@Shadow
	protected GeoBone rightArm;
	@Shadow
	protected GeoBone leftArm;

	@Shadow
	protected abstract void setBoneVisible(GeoBone bone, boolean visible);

	@Inject(method = "preRender(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/item/Item;Lsoftware/bernie/geckolib/cache/object/BakedGeoModel;Lnet/minecraft/client/renderer/MultiBufferSource;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZFIII)V",
		at = @At("TAIL"))
	private void ucm$armsOnly(CallbackInfo ci) {
		if (currentEntity != FirstPerson.drawing) return;
		setBoneVisible(body, false);
		if (!FirstPerson.showsArm(HumanoidArm.RIGHT)) setBoneVisible(rightArm, false);
		if (!FirstPerson.showsArm(HumanoidArm.LEFT)) setBoneVisible(leftArm, false);
	}
}
