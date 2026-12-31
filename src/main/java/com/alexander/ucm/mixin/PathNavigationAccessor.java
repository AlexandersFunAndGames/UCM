package com.alexander.ucm.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(PathNavigation.class)
public interface PathNavigationAccessor {
	@Accessor("targetPos")
	void ucm$setTargetPos(BlockPos pos);

	@Accessor("reachRange")
	int ucm$getReachRange();

	@Accessor("reachRange")
	void ucm$setReachRange(int range);

	@Invoker("canUpdatePath")
	boolean ucm$canUpdatePath();
}
