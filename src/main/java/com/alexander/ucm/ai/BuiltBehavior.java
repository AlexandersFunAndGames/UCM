package com.alexander.ucm.ai;

import javax.annotation.Nullable;

// behaviors from BehaviorBuilder are all one anonymous class, so they remember who built them
public interface BuiltBehavior {
	@Nullable
	Class<?> ucm$builder();

	void ucm$setBuilder(Class<?> builder);
}
