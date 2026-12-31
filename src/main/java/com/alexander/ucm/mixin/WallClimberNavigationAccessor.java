package com.alexander.ucm.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.navigation.WallClimberNavigation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import javax.annotation.Nullable;

@Mixin(WallClimberNavigation.class)
public interface WallClimberNavigationAccessor {
	@Accessor("pathToPosition")
	@Nullable
	BlockPos ucm$getPathToPosition();

	@Accessor("pathToPosition")
	void ucm$setPathToPosition(@Nullable BlockPos pos);
}
