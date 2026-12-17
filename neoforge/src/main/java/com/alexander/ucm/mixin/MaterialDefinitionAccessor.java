package com.alexander.ucm.mixin;

import net.minecraft.client.model.geom.builders.MaterialDefinition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MaterialDefinition.class)
public interface MaterialDefinitionAccessor {
	@Accessor("xTexSize")
	int ucm$getWidth();

	@Accessor("yTexSize")
	int ucm$getHeight();
}
