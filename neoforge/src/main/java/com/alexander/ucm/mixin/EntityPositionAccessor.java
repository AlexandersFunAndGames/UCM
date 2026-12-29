package com.alexander.ucm.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// setPos would move the entity to another chunk section
@Mixin(Entity.class)
public interface EntityPositionAccessor {
	@Accessor("position")
	void ucm$setPosition(Vec3 position);
}
