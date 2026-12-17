package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.anim.BakedPart;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import javax.annotation.Nullable;

@Mixin(ModelPart.class)
public abstract class ModelPartMixin implements BakedPart {
	@Unique
	@Nullable
	private ModelPart ucm$root;

	@Unique
	@Nullable
	private ModelLayerLocation ucm$layer;

	@Override
	@Nullable
	public ModelPart ucm$root() {
		return ucm$root;
	}

	@Override
	@Nullable
	public ModelLayerLocation ucm$layer() {
		return ucm$layer;
	}

	@Override
	public void ucm$setBaked(ModelPart root, @Nullable ModelLayerLocation layer) {
		ucm$root = root;
		ucm$layer = layer;
	}
}
