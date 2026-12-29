package com.alexander.ucm.neoforge.client.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;

import javax.annotation.Nullable;

public interface BakedPart {
	@Nullable
	ModelPart ucm$root();

	@Nullable
	ModelLayerLocation ucm$layer();

	@Nullable
	String ucm$name();

	Bone ucm$bone();

	void ucm$setBaked(ModelPart root, @Nullable ModelLayerLocation layer, @Nullable String name);

	void ucm$pose(PoseStack pose);

	void ucm$unpose();
}
