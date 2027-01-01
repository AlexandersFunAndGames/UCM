package com.alexander.ucm.mixin.irons_artifice;

import com.alexander.ucm.neoforge.compat.irons_artifice.GunModels;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.redspace.irons_artifice.item.GunItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

@Mixin(value = GeoModel.class, remap = false)
public abstract class GeoModelMixin<T extends GeoAnimatable> {
	@SuppressWarnings("unchecked")
	@ModifyReturnValue(method = "getAnimation(Lsoftware/bernie/geckolib/animatable/GeoAnimatable;Ljava/lang/String;)Lsoftware/bernie/geckolib/animation/Animation;", at = @At("RETURN"))
	private Animation ucm$gunAnimation(Animation found, T animatable, String name) {
		return found == null && animatable instanceof GunItem ? GunModels.animation((GeoModel<T>) (Object) this, animatable, name) : found;
	}
}
