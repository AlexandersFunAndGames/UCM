package com.alexander.ucm.mixin;

import net.minecraft.client.model.geom.builders.CubeDefinition;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.UVPair;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(CubeDefinition.class)
public interface CubeDefinitionAccessor {
	@Accessor("origin")
	Vector3f ucm$getOrigin();

	@Accessor("dimensions")
	Vector3f ucm$getSize();

	@Accessor("grow")
	CubeDeformation ucm$getGrow();

	@Accessor("mirror")
	boolean ucm$isMirror();

	@Accessor("texCoord")
	UVPair ucm$getUv();
}
