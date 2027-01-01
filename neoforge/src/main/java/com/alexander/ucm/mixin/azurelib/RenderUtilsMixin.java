package com.alexander.ucm.mixin.azurelib;

import com.alexander.ucm.neoforge.client.EffectStage;
import com.alexander.ucm.neoforge.client.anim.MobPose;
import com.mojang.blaze3d.vertex.PoseStack;
import mod.azure.azurelib.common.cache.object.GeoCube;
import mod.azure.azurelib.common.cache.object.GeoQuad;
import mod.azure.azurelib.common.cache.object.GeoVertex;
import mod.azure.azurelib.common.model.AzBone;
import mod.azure.azurelib.common.util.client.RenderUtils;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

// every renderer starts a bone with this, the pose is still the parent's
@Mixin(value = RenderUtils.class, remap = false)
public abstract class RenderUtilsMixin {
	@Inject(method = "translateMatrixToBone(Lcom/mojang/blaze3d/vertex/PoseStack;Lmod/azure/azurelib/common/model/AzBone;)V", at = @At("HEAD"))
	private static void ucm$drawn(PoseStack pose, AzBone bone, CallbackInfo ci) {
		EffectStage.drawing.anchors.geoBone(bone, pose, bone.getPivotX(), bone.getPivotY(), bone.getPivotZ());
		if (!MobPose.measures(bone)) return;
		List<Vector3f> corners = new ArrayList<>();
		if (!bone.isHidden()) {
			for (GeoCube cube : bone.getCubes()) {
				PoseStack at = new PoseStack();
				RenderUtils.translateToPivotPoint(at, cube);
				RenderUtils.rotateMatrixAroundCube(at, cube);
				RenderUtils.translateAwayFromPivotPoint(at, cube);
				for (GeoQuad quad : cube.quads()) {
					if (quad == null) continue;
					for (GeoVertex vertex : quad.vertices()) corners.add(at.last().pose().transformPosition(vertex.position(), new Vector3f()));
				}
			}
		}
		MobPose.drawn(bone, pose, new Vector3f(bone.getPivotX(), bone.getPivotY(), bone.getPivotZ()), corners);
	}
}
