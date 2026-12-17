package com.alexander.ucm.ai;

import net.minecraft.world.entity.ai.behavior.BehaviorControl;

import javax.annotation.Nullable;
import java.util.List;

// behaviors from BehaviorBuilder are all one anonymous class, so they remember who built them
public interface BuiltBehavior {
	@Nullable
	Class<?> ucm$builder();

	void ucm$setBuilder(Class<?> builder);

	@Nullable
	List<BehaviorControl<?>> ucm$children();

	void ucm$setChildren(List<BehaviorControl<?>> children);
}
