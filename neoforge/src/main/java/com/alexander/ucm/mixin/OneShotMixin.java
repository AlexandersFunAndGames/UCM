package com.alexander.ucm.mixin;

import com.alexander.ucm.ai.BuiltBehavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.OneShot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import javax.annotation.Nullable;
import java.util.List;

@Mixin(OneShot.class)
public abstract class OneShotMixin implements BuiltBehavior {
	@Unique
	@Nullable
	private Class<?> ucm$builder;
	@Unique
	@Nullable
	private List<BehaviorControl<?>> ucm$children;

	@Override
	@Nullable
	public Class<?> ucm$builder() {
		return ucm$builder;
	}

	@Override
	public void ucm$setBuilder(Class<?> builder) {
		ucm$builder = builder;
	}

	@Override
	@Nullable
	public List<BehaviorControl<?>> ucm$children() {
		return ucm$children;
	}

	@Override
	public void ucm$setChildren(List<BehaviorControl<?>> children) {
		ucm$children = children;
	}
}
