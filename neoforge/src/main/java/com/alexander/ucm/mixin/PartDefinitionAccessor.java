package com.alexander.ucm.mixin;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;
import java.util.Map;

@Mixin(PartDefinition.class)
public interface PartDefinitionAccessor {
	@Accessor("cubes")
	List<CubeDefinition> ucm$getCubes();

	@Accessor("partPose")
	PartPose ucm$getPose();

	@Accessor("children")
	Map<String, PartDefinition> ucm$getChildren();
}
