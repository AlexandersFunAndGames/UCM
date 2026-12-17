package com.alexander.ucm.mixin;

import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.monster.Drowned;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Drowned.class)
public interface DrownedAccessor {
	@Accessor("groundNavigation")
	GroundPathNavigation ucm$groundNavigation();

	@Accessor("waterNavigation")
	WaterBoundPathNavigation ucm$waterNavigation();
}
