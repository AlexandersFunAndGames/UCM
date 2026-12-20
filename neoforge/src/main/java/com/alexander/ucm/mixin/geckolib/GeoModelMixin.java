package com.alexander.ucm.mixin.geckolib;

import com.alexander.ucm.neoforge.client.anim.GeckoAnimations;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

@Mixin(value = GeoModel.class, remap = false)
public abstract class GeoModelMixin<T extends GeoAnimatable> {
	@SuppressWarnings("unchecked")
	@ModifyReturnValue(method = "getAnimation(Lsoftware/bernie/geckolib/animatable/GeoAnimatable;Ljava/lang/String;)Lsoftware/bernie/geckolib/animation/Animation;", at = @At("RETURN"))
	private Animation ucm$playCopy(Animation found, T animatable, String name) {
		return GeckoAnimations.playing((GeoModel<GeoAnimatable>) (Object) this, animatable, name, found);
	}
}
