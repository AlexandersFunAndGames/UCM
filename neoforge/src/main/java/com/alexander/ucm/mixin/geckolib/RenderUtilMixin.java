package com.alexander.ucm.mixin.geckolib;

import com.alexander.ucm.neoforge.client.EffectStage;
import com.alexander.ucm.neoforge.client.anim.MobPose;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.util.RenderUtil;

import java.util.ArrayList;
import java.util.List;

// every renderer starts a bone with this, the pose is still the parent's
@Mixin(value = RenderUtil.class, remap = false)
public abstract class RenderUtilMixin {
	@Inject(method = "translateMatrixToBone(Lcom/mojang/blaze3d/vertex/PoseStack;Lsoftware/bernie/geckolib/cache/object/GeoBone;)V", at = @At("HEAD"))
	private static void ucm$drawn(PoseStack pose, GeoBone bone, CallbackInfo ci) {
		EffectStage.drawing.anchors.geoBone(bone, pose, bone.getPivotX(), bone.getPivotY(), bone.getPivotZ());
		if (!MobPose.measures(bone)) return;
		List<Vector3f> corners = new ArrayList<>();
		if (!bone.isHidden()) {
			for (GeoCube cube : bone.getCubes()) {
				PoseStack at = new PoseStack();
				RenderUtil.translateToPivotPoint(at, cube);
				RenderUtil.rotateMatrixAroundCube(at, cube);
				RenderUtil.translateAwayFromPivotPoint(at, cube);
				for (GeoQuad quad : cube.quads()) {
					if (quad == null) continue;
					for (GeoVertex vertex : quad.vertices()) corners.add(at.last().pose().transformPosition(vertex.position(), new Vector3f()));
				}
			}
		}
		MobPose.drawn(bone, pose, new Vector3f(bone.getPivotX(), bone.getPivotY(), bone.getPivotZ()), corners);
	}
}
