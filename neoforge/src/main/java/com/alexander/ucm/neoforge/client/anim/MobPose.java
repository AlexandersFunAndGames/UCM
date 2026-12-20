package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.mixin.ModelPartAccessor;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public final class MobPose {
	@Nullable
	private static MobPose drawing;

	private final Entity entity;
	@Nullable
	private Object model;
	private Map<String, Bone> bones = Map.of();
	private final Map<Object, DrawnBone> drawable = new IdentityHashMap<>();
	private final Map<Object, Values> before = new IdentityHashMap<>();
	private final Map<ModelPart, Matrix4f> parents = new HashMap<>();
	private final Map<Object, Part> drawn = new IdentityHashMap<>();
	private final Map<String, Part> parts = new HashMap<>();
	private boolean holdsItems;

	public record Values(Vector3f position, Vector3f rotation, Vector3f scale) {
		private Values from(Vector3f pivot) {
			position.add(pivot);
			return this;
		}
	}

	public record Part(Matrix4f parent, Values initial, Values vanilla, Values posed, Vector3f min, Vector3f max, Supplier<List<Vector3f>> faces) {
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
		pose.bones.forEach((name, bone) -> {
			if (bone instanceof DrawnBone found && pose.drawn.containsKey(found.part())) pose.parts.put(name, pose.drawn.get(found.part()));
		});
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
			if (!(bone instanceof DrawnBone found)) continue;
			drawing.drawable.put(found.part(), found);
			drawing.before.put(found.part(), found.now());
		}
	}

	public static void posed(Object model, Entity entity, PoseStack pose, List<? extends RenderLayer<?, ?>> layers) {
		if (drawing == null || drawing.entity != entity || drawing.model != model) return;
		drawing.holdsItems = layers.stream().anyMatch(ItemInHandLayer.class::isInstance);
		ModelPart root = ModelPartBones.root(model);
		if (root == null) return;
		PoseStack at = new PoseStack();
		at.mulPose(pose.last().pose());
		drawing.walk(root, at, true);
	}

	static void before(ModelPart part) {
		if (!measures(part) || !(drawing.model instanceof ModelPart)) return;
		drawing.before.put(part, drawing.drawable.get(part).now());
	}

	public static void drawn(ModelPart part, PoseStack pose) {
		if (drawing == null) return;
		Matrix4f parent = drawing.parents.remove(part);
		if (parent != null) parent.set(pose.last().pose());
		else if (measures(part) && drawing.model instanceof ModelPart) drawing.add(part, new Matrix4f(pose.last().pose()), true);
	}

	public static void drawn(Object box, PoseStack pose) {
		if (measures(box)) drawing.add(box, new Matrix4f(pose.last().pose()), new Vector3f(), FieldBones.corners(box), () -> FieldBones.faces(box));
	}

	public static void drawn(Object bone, PoseStack pose, Vector3f pivot, List<Vector3f> corners) {
		corners.forEach(corner -> corner.mul(16).sub(pivot).mul(-1, -1, 1));
		drawing.add(bone, new Matrix4f(pose.last().pose()).scale(-1, -1, 1), pivot.mul(-1, -1, 1), corners, () -> corners);
	}

	public static boolean measures(Object part) {
		return drawing != null && drawing.drawable.containsKey(part) && !drawing.drawn.containsKey(part);
	}

	private void add(ModelPart part, Matrix4f parent, boolean shown) {
		boolean draws = shown && part.visible && !part.skipDraw;
		add(part, parent, new Vector3f(), draws ? ModelPartBones.corners(part) : List.of(), draws ? () -> ModelPartBones.faces(part) : List::of);
	}

	private void add(Object part, Matrix4f parent, Vector3f pivot, List<Vector3f> corners, Supplier<List<Vector3f>> faces) {
		DrawnBone bone = drawable.get(part);
		if (bone == null) return;
		Vector3f min = new Vector3f(corners.isEmpty() ? 0 : Float.MAX_VALUE), max = new Vector3f(corners.isEmpty() ? 0 : -Float.MAX_VALUE);
		for (Vector3f corner : corners) {
			min.min(corner);
			max.max(corner);
		}
		drawn.put(part, new Part(parent, bone.initial().from(pivot), before.get(part).from(pivot), bone.now().from(pivot), min, max, faces));
	}

	private void walk(ModelPart part, PoseStack at, boolean shown) {
		Matrix4f parent = new Matrix4f(at.last().pose());
		parents.put(part, parent);
		add(part, parent, shown);
		at.pushPose();
		part.translateAndRotate(at);
		((ModelPartAccessor) (Object) part).ucm$getChildren().values().forEach(child -> walk(child, at, shown && part.visible));
		at.popPose();
	}
}
