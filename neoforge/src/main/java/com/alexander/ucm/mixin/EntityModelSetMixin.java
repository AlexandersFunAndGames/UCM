package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.anim.ModelPartBones;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(EntityModelSet.class)
public abstract class EntityModelSetMixin {
	// emf swaps the whole tree in here, name the one that gets drawn
	@WrapMethod(method = "bakeLayer")
	private ModelPart ucm$index(ModelLayerLocation layer, Operation<ModelPart> original) {
		ModelPart root = original.call(layer);
		ModelPartBones.index(root, layer);
		return root;
	}
}
