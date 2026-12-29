package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.mixin.ModelPartAccessor;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ModelPartBones implements BoneAdapter {
	private static final Map<Class<?>, List<Field>> FIELDS = new HashMap<>();

	public static void index(ModelPart root, ModelLayerLocation layer) {
		((BakedPart) (Object) root).ucm$setBaked(root, layer, "root");
		root.getAllParts().forEach(parent -> ((ModelPartAccessor) (Object) parent).ucm$getChildren()
			.forEach((name, child) -> ((BakedPart) (Object) child).ucm$setBaked(root, null, name)));
	}

	public static Bone bone(ModelPart part) {
		return new PartBone(part);
	}

	static List<Vector3f> corners(ModelPart part) {
		List<Vector3f> corners = new ArrayList<>();
		for (ModelPart.Cube cube : ((ModelPartAccessor) (Object) part).ucm$getCubes()) {
			corners.add(new Vector3f(cube.minX, cube.minY, cube.minZ));
			corners.add(new Vector3f(cube.maxX, cube.maxY, cube.maxZ));
		}
		return corners;
	}

	public static List<Vector3f> faces(ModelPart part) {
		List<Vector3f> faces = new ArrayList<>();
		((ModelPartAccessor) (Object) part).ucm$getCubes().forEach(cube -> faces(cube, faces));
		return faces;
	}

	public static void faces(ModelPart.Cube cube, List<Vector3f> faces) {
		PoseStack pixels = new PoseStack();
		pixels.scale(16, 16, 16);
		cube.compile(pixels.last(), new Corners(faces), 0, 0, 0);
	}

	@Nullable
	static ModelPart part(@Nullable Bone bone) {
		return bone instanceof PartBone part ? part.part : null;
	}

	@Nullable
	public static ModelLayerLocation layer(Model model) {
		ModelPart part = root(model);
		ModelPart root = part == null ? null : ((BakedPart) (Object) part).ucm$root();
		return root == null ? null : ((BakedPart) (Object) root).ucm$layer();
	}

	@Nullable
	@Override
	public Map<String, Bone> bones(Object model) {
		Map<String, Bone> bones = new LinkedHashMap<>();
		if (model instanceof ModelPart parts) {
			children(parts, bones);
			return bones;
		}
		if (!(model instanceof Model)) return null;
		ModelPart root = root(model);
		if (root != null) {
			if (model instanceof HierarchicalModel) bones.put("root", new PartBone(root));
			children(root, bones);
			return bones;
		}
		for (Field field : FIELDS.computeIfAbsent(model.getClass(), ModelPartBones::fields)) {
			ModelPart part = part(field, model);
			if (part == null) continue;
			bones.putIfAbsent(field.getName(), new PartBone(part));
			children(part, bones);
		}
		return bones.isEmpty() ? null : bones;
	}

	@Nullable
	static ModelPart root(Object model) {
		if (model instanceof HierarchicalModel<?> hierarchical) return hierarchical.root();
		for (Field field : FIELDS.computeIfAbsent(model.getClass(), ModelPartBones::fields)) {
			ModelPart part = part(field, model);
			ModelPart root = part == null ? null : ((BakedPart) (Object) part).ucm$root();
			if (root != null) return root;
		}
		return null;
	}

	// the parts from root down to wanted
	static boolean path(ModelPart root, ModelPart wanted, List<ModelPart> path) {
		path.add(root);
		if (root == wanted) return true;
		for (ModelPart child : ((ModelPartAccessor) (Object) root).ucm$getChildren().values()) {
			if (path(child, wanted, path)) return true;
		}
		path.removeLast();
		return false;
	}

	private static void children(ModelPart part, Map<String, Bone> bones) {
		part.getAllParts().forEach(parent -> ((ModelPartAccessor) (Object) parent).ucm$getChildren()
			.forEach((name, child) -> bones.computeIfAbsent(name, n -> new PartBone(child))));
	}

	@Nullable
	private static ModelPart part(Field field, Object model) {
		try {
			return (ModelPart) field.get(model);
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	private static List<Field> fields(Class<?> type) {
		List<Field> fields = new ArrayList<>();
		for (Class<?> c = type; c != Object.class; c = c.getSuperclass()) {
			for (Field field : c.getDeclaredFields()) {
				if (field.getType() == ModelPart.class && !Modifier.isStatic(field.getModifiers()) && field.trySetAccessible()) fields.add(field);
			}
		}
		return fields;
	}

	private static final class PartBone implements DrawnBone {
		private final ModelPart part;
		private float x, y, z, xRot, yRot, zRot, xScale, yScale, zScale;
		private boolean visible;

		PartBone(ModelPart part) {
			this.part = part;
		}

		@Override
		public Object part() {
			return part;
		}

		@Override
		public List<DrawnBone> children() {
			return ((ModelPartAccessor) (Object) part).ucm$getChildren().values().stream().<DrawnBone>map(PartBone::new).toList();
		}

		@Override
		public MobPose.Values now() {
			return new MobPose.Values(new Vector3f(part.x, part.y, part.z), new Vector3f(part.xRot, part.yRot, part.zRot),
				new Vector3f(part.xScale, part.yScale, part.zScale));
		}

		@Override
		public MobPose.Values initial() {
			PartPose pose = part.getInitialPose();
			return new MobPose.Values(new Vector3f(pose.x, pose.y, pose.z), new Vector3f(pose.xRot, pose.yRot, pose.zRot), new Vector3f(1));
		}

		@Override
		public void save() {
			x = part.x;
			y = part.y;
			z = part.z;
			xRot = part.xRot;
			yRot = part.yRot;
			zRot = part.zRot;
			xScale = part.xScale;
			yScale = part.yScale;
			zScale = part.zScale;
			visible = part.visible;
		}

		@Override
		public void restore() {
			part.x = x;
			part.y = y;
			part.z = z;
			part.xRot = xRot;
			part.yRot = yRot;
			part.zRot = zRot;
			part.xScale = xScale;
			part.yScale = yScale;
			part.zScale = zScale;
			part.visible = visible;
		}

		@Override
		public void add(int channel, float x, float y, float z) {
			switch (channel) {
				case ROTATION -> {
					part.xRot += x;
					part.yRot += y;
					part.zRot += z;
				}
				case POSITION -> {
					part.x += x;
					part.y += y;
					part.z += z;
				}
				default -> {
					part.xScale += x;
					part.yScale += y;
					part.zScale += z;
				}
			}
		}

		@Override
		public void blend(int channel, float x, float y, float z, float weight) {
			PartPose initial = part.getInitialPose();
			switch (channel) {
				case ROTATION -> {
					part.xRot = Mth.lerp(weight, part.xRot, initial.xRot + x);
					part.yRot = Mth.lerp(weight, part.yRot, initial.yRot + y);
					part.zRot = Mth.lerp(weight, part.zRot, initial.zRot + z);
				}
				case POSITION -> {
					part.x = Mth.lerp(weight, part.x, initial.x + x);
					part.y = Mth.lerp(weight, part.y, initial.y + y);
					part.z = Mth.lerp(weight, part.z, initial.z + z);
				}
				default -> {
					part.xScale = Mth.lerp(weight, part.xScale, x);
					part.yScale = Mth.lerp(weight, part.yScale, y);
					part.zScale = Mth.lerp(weight, part.zScale, z);
				}
			}
		}
	}
}
