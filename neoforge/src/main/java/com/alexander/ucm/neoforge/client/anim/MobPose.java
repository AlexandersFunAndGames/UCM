package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.mixin.ModelPartAccessor;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class MobPose {
	@Nullable
	private static MobPose drawing;

	private final Entity entity;
	@Nullable
	private Object model;
	private Map<String, Bone> bones = Map.of();
	private final Map<ModelPart, Values> before = new HashMap<>();
	private final Map<ModelPart, Matrix4f> parents = new HashMap<>();
	private final Map<String, Part> parts = new HashMap<>();
	private boolean holdsItems;

	public record Values(Vector3f position, Vector3f rotation, Vector3f scale) {
		private static Values now(ModelPart part) {
			return new Values(new Vector3f(part.x, part.y, part.z), new Vector3f(part.xRot, part.yRot, part.zRot), new Vector3f(part.xScale, part.yScale, part.zScale));
		}

		private static Values initial(PartPose pose) {
			return new Values(new Vector3f(pose.x, pose.y, pose.z), new Vector3f(pose.xRot, pose.yRot, pose.zRot), new Vector3f(1));
		}
	}

	public record Part(ModelPart part, Matrix4f parent, Values initial, Values vanilla, Values posed) {
	}

	private MobPose(Entity entity) {
		this.entity = entity;
	}

	public static MobPose of(Entity entity, Runnable draw) {
		MobPose pose = new MobPose(entity);
		drawing = pose;
		try {
			draw.run();
		} finally {
			drawing = null;
		}
		return pose;
	}

	public Map<String, Bone> bones() {
		return bones;
	}

	public Map<String, Part> parts() {
		return parts;
	}

	public boolean holdsItems() {
		return holdsItems;
	}

	static void start(Object model, Entity entity) {
		if (drawing == null || drawing.entity != entity || drawing.model != null) return;
		drawing.model = model;
		drawing.bones = ModelAnimator.bones(model);
		for (Bone bone : drawing.bones.values()) {
			ModelPart part = ModelPartBones.part(bone);
			if (part != null) drawing.before.put(part, Values.now(part));
		}
	}

	public static void posed(Object model, Entity entity, PoseStack pose, List<? extends RenderLayer<?, ?>> layers) {
		if (drawing == null || drawing.entity != entity || drawing.model != model) return;
		drawing.holdsItems = layers.stream().anyMatch(ItemInHandLayer.class::isInstance);
		ModelPart root = ModelPartBones.root(model);
		if (root == null) return;
		PoseStack at = new PoseStack();
		at.mulPose(pose.last().pose());
		Map<ModelPart, Matrix4f> parents = drawing.parents;
		walk(root, at, parents);
		drawing.bones.forEach((name, bone) -> {
			ModelPart part = ModelPartBones.part(bone);
			if (parents.containsKey(part)) drawing.parts.put(name, new Part(part, parents.get(part), Values.initial(part.getInitialPose()), drawing.before.get(part), Values.now(part)));
		});
	}

	public static void drawn(ModelPart part, PoseStack pose) {
		Matrix4f parent = drawing == null ? null : drawing.parents.remove(part);
		if (parent != null) parent.set(pose.last().pose());
	}

	private static void walk(ModelPart part, PoseStack at, Map<ModelPart, Matrix4f> parents) {
		parents.put(part, new Matrix4f(at.last().pose()));
		at.pushPose();
		part.translateAndRotate(at);
		((ModelPartAccessor) (Object) part).ucm$getChildren().values().forEach(child -> walk(child, at, parents));
		at.popPose();
	}
}
