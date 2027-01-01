package com.alexander.ucm.mixin;

import com.alexander.ucm.neoforge.client.EffectStage;
import com.alexander.ucm.neoforge.client.anim.BakedPart;
import com.alexander.ucm.neoforge.client.anim.Bone;
import com.alexander.ucm.neoforge.client.anim.MobPose;
import com.alexander.ucm.neoforge.client.anim.ModelAnimator;
import com.alexander.ucm.neoforge.client.anim.ModelPartBones;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import javax.annotation.Nullable;

@Mixin(ModelPart.class)
public abstract class ModelPartMixin implements BakedPart {
	@Unique
	@Nullable
	private ModelPart ucm$root;

	@Unique
	@Nullable
	private ModelLayerLocation ucm$layer;

	@Unique
	@Nullable
	private String ucm$name;

	@Unique
	@Nullable
	private Bone ucm$bone;

	@Unique
	@Nullable
	private Bone ucm$posed;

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
	@Nullable
	public String ucm$name() {
		return ucm$name;
	}

	@Override
	public Bone ucm$bone() {
		if (ucm$bone == null) ucm$bone = ModelPartBones.bone((ModelPart) (Object) this);
		return ucm$bone;
	}

	@Override
	public void ucm$setBaked(ModelPart root, @Nullable ModelLayerLocation layer, @Nullable String name) {
		ucm$root = root;
		ucm$layer = layer;
		ucm$name = name;
	}

	@Override
	public void ucm$pose(PoseStack pose) {
		// still posed if a cancel skipped our TAIL
		ucm$unpose();
		Bone posed = ModelAnimator.pose((ModelPart) (Object) this);
		MobPose.drawn((ModelPart) (Object) this, pose);
		EffectStage.drawing.anchors.part((ModelPart) (Object) this, pose);
		if (posed != null) ucm$posed = posed;
	}

	@Override
	public void ucm$unpose() {
		if (ucm$posed == null) return;
		ucm$posed.restore();
		ucm$posed = null;
	}

	@Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V", at = @At("HEAD"))
	private void ucm$before(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color, CallbackInfo ci) {
		ucm$pose(pose);
	}

	@Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V", at = @At("TAIL"))
	private void ucm$after(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color, CallbackInfo ci) {
		ucm$unpose();
	}
}
