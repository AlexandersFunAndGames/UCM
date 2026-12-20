package com.alexander.ucm.mixin.geckolib;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import software.bernie.geckolib.animatable.instance.SingletonAnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;

@Mixin(value = SingletonAnimatableInstanceCache.class, remap = false)
public interface SingletonAnimatableInstanceCacheAccessor {
	@Accessor("managers")
	Long2ObjectMap<AnimatableManager<?>> ucm$getManagers();
}
