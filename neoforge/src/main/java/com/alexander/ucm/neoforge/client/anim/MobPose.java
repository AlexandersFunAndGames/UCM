package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.mixin.ModelPartAccessor;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

public final class MobPose {
	@Nullable
	private static MobPose drawing;

	private final Entity entity;
	@Nullable
	private Object model;
	private Map<String, Bone> bones = Map.of();
	// by identity, geckolib bones with the same name are equals()
	private final Map<Object, DrawnBone> drawable = new IdentityHashMap<>();
	private final Map<Object, Values> before = new IdentityHashMap<>(), under = new IdentityHashMap<>();
	private final Map<ModelPart, Matrix4f> parents = new HashMap<>();
	private final Map<Object, Part> drawn = new IdentityHashMap<>();
	private final Map<String, Part> parts = new HashMap<>();
	private final Map<String, Part> items = new HashMap<>();
	private boolean holdsItems;

	public record Values(Vector3f position, Vector3f rotation, Vector3f scale) {
		private Values from(Vector3f pivot) {
			position.add(pivot);
			return this;
		}
	}

	public record Part(Matrix4f parent, Values initial, Values vanilla, Values under, Values posed, Vector3f min, Vector3f max,
					   Supplier<List<Vector3f>> faces) {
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

	public Set<String> doubles() {
		Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
		Set<String> doubles = new HashSet<>();
		bones.forEach((name, bone) -> {
			if (bone instanceof DrawnBone found && !seen.add(found.part())) doubles.add(name);
		});
		return doubles;
	}

	// sleeves and such only look attached, they don't move with the part under them
	public Set<String> outer() {
		return model instanceof PlayerModel<?> ? ModelAnimator.OUTER.keySet() : Set.of();
	}

	public Map<String, String> parents() {
		Map<Object, String> names = new IdentityHashMap<>();
		bones.forEach((name, bone) -> {
			if (bone instanceof DrawnBone found) names.putIfAbsent(found.part(), name);
		});
		Map<String, String> parents = new HashMap<>();
		Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
		bones.forEach((name, bone) -> {
			if (bone instanceof DrawnBone found) adopt(found, names.get(found.part()), names, parents, seen);
		});
		if (model instanceof PlayerModel<?>) parents.putAll(ModelAnimator.OUTER);
		if (holdsItems) {
			parents.put("right_item", "right_arm");
			parents.put("left_item", "left_arm");
		}
		parents.values().removeIf(parent -> !bones.containsKey(parent));
		return parents;
	}

	private static void adopt(DrawnBone bone, String parent, Map<Object, String> names, Map<String, String> parents, Set<Object> seen) {
		if (!seen.add(bone.part())) return;
		for (DrawnBone child : bone.children()) {
			String name = names.get(child.part());
			if (name == null) adopt(child, parent, names, parents, seen);
			// some mods put a box in its own children, no parent cycles
			else if (!name.equals(parent) && !under(parents, parent, name)) parents.putIfAbsent(name, parent);
		}
	}

	public static boolean under(Map<String, String> parents, String bone, String above) {
		for (String at = parents.get(bone); at != null; at = parents.get(at)) if (at.equals(above)) return true;
		return false;
	}

	public Map<String, Part> parts() {
		return parts;
	}

	public Map<String, Part> items() {
		return items;
	}

	public boolean holdsItems() {
		return holdsItems;
	}

	// only the first model counts, layers bring their own models after it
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

	static void before(Object model) {
		if (drawing != null && drawing.model == model) drawing.drawable.forEach((part, bone) -> drawing.before.put(part, bone.now()));
	}

	static void under(Object model) {
		if (drawing != null && drawing.model == model) drawing.drawable.forEach((part, bone) -> drawing.under.put(part, bone.now()));
	}

	public static void posed(Object model, Entity entity, PoseStack pose, List<? extends RenderLayer<?, ?>> layers) {
		if (drawing == null || drawing.entity != entity || drawing.model != model) return;
		drawing.holdsItems = layers.stream().anyMatch(ItemInHandLayer.class::isInstance);
		ModelPart root = ModelPartBones.root(model);
		if (root == null) return;
		PoseStack stack = new PoseStack();
		stack.mulPose(pose.last().pose());
		drawing.walk(root, stack, true);
	}

	// the dragon renderer moves parts right before drawing them, after start() ran
	static void before(ModelPart part) {
		if (!measures(part) || !(drawing.model instanceof ModelPart)) return;
		drawing.before.put(part, drawing.drawable.get(part).now());
	}

	static void under(ModelPart part) {
		if (measures(part) && drawing.model instanceof ModelPart) drawing.under.put(part, drawing.drawable.get(part).now());
	}

	// rabbits shrink while drawing, take the real matrix from the first draw only
	public static void drawn(ModelPart part, PoseStack pose) {
		if (drawing == null) return;
		Matrix4f parent = drawing.parents.remove(part);
		if (parent != null) parent.set(pose.last().pose());
		else if (measures(part) && drawing.model instanceof ModelPart) drawing.add(part, new Matrix4f(pose.last().pose()), true);
	}

	public static void drawn(Object box, PoseStack pose) {
		if (measures(box)) drawing.add(box, new Matrix4f(pose.last().pose()), new Vector3f(), FieldBones.corners(box), () -> FieldBones.faces(box));
	}

	// geckolib y is up and x flipped, half a turn around z gives ModelPart space
	// corners are in blocks from the model origin, not the pivot
	public static void drawn(Object bone, PoseStack pose, Vector3f pivot, List<Vector3f> corners) {
		corners.forEach(corner -> corner.mul(16).sub(pivot).mul(-1, -1, 1));
		drawing.add(bone, new Matrix4f(pose.last().pose()).scale(-1, -1, 1), pivot.mul(-1, -1, 1), corners, () -> corners);
	}

	public static void held(LivingEntity entity, ItemStack stack, HumanoidArm side, PoseStack pose, FirstPerson.Hand hand) {
		if (drawing == null || drawing.entity != entity) return;
		boolean right = side == HumanoidArm.RIGHT;
		Matrix4f grip = new Matrix4f(pose.last().pose()).translate((right ? -1 : 1) / 16F, 0.625F, -0.125F);
		Values rest = new Values(new Vector3f(), new Vector3f(), new Vector3f(1));
		Values posed = new Values(new Vector3f(hand.position), new Vector3f(hand.rotation), new Vector3f(hand.scale));
		Part item = new Part(grip, rest, rest, rest, posed, new Vector3f(), new Vector3f(), () -> BladeSampler.corners(entity, stack, right));
		drawing.items.put(right ? "right_item" : "left_item", item);
	}

	public static boolean measures(Object part) {
		return drawing != null && drawing.drawable.containsKey(part) && !drawing.drawn.containsKey(part);
	}

	private void add(ModelPart part, Matrix4f parent, boolean shown) {
		// check visibility now, a breeze hides half its model again for the eyes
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
		Values vanilla = before.get(part).from(pivot);
		Values without = under.containsKey(part) ? under.get(part).from(pivot) : vanilla;
		drawn.put(part, new Part(parent, bone.initial().from(pivot), vanilla, without, bone.now().from(pivot), min, max, faces));
	}

	// visible=false hides the children too, skipDraw only the own cubes
	private void walk(ModelPart part, PoseStack stack, boolean shown) {
		Matrix4f parent = new Matrix4f(stack.last().pose());
		parents.put(part, parent);
		add(part, parent, shown);
		stack.pushPose();
		part.translateAndRotate(stack);
		((ModelPartAccessor) (Object) part).ucm$getChildren().values().forEach(child -> walk(child, stack, shown && part.visible));
		stack.popPose();
	}
}
