package com.alexander.ucm.mixin;

import com.alexander.ucm.ai.BuiltBehavior;
import net.minecraft.world.entity.ai.behavior.OneShot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import javax.annotation.Nullable;

@Mixin(OneShot.class)
public abstract class OneShotMixin implements BuiltBehavior {
	@Unique
	@Nullable
	private Class<?> ucm$builder;

	@Override
	@Nullable
	public Class<?> ucm$builder() {
		return ucm$builder;
	}

	@Override
	public void ucm$setBuilder(Class<?> builder) {
		ucm$builder = builder;
	}
}
