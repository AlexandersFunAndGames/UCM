package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.anim.Playing;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import traben.entity_model_features.EMFAnimationApi;
import traben.entity_model_features.models.IEMFModel;
import traben.entity_model_features.models.parts.EMFModelPartCustom;
import traben.entity_model_features.models.parts.EMFModelPartRoot;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class EmfCompat {
	record StandIn(List<ModelPart> bone, List<ModelPart> parents, ModelPart part, MobPose.Values packed, Matrix4f before) {
	}

	public static void register() {
		try {
			EMFAnimationApi.registerAnimationHook(new EMFAnimationApi.EMFAnimationHook() {
				// eyes and other layers draw the mob again, emf would animate over our pose there
				@Override
				public boolean onAnimationStart(AnimationContext context, boolean cancelled) {
					return context.animatingModelRoot() != root(ModelAnimator.followed);
				}
			});
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	// animateModelForEntity looks right but makes emf animate again on the first draw
	// false when the pack has no model for it
	static boolean animate(Object model) {
		EMFModelPartRoot root = root(model);
		// a pack animation that fails outside a mob's render is off until the next reload
		if (root == null || EMFAnimationApi.getCurrentEntity() == null) return false;
		root.animate();
		return true;
	}

	// a pack can empty a bone and draw it as its own part, only the name tells, head2 for head
	static List<StandIn> standIns(Object model, List<Playing> playing) {
		EMFModelPartRoot root = root(model);
		if (root == null) return List.of();
		Set<String> keyed = new HashSet<>();
		for (Playing p : playing) keyed.addAll(p.animation().bones().keySet());
		Map<String, Bone> bones = ModelAnimator.bones(model);
		Map<String, String> wanted = new HashMap<>();
		for (String name : keyed) {
			ModelPart bone = ModelPartBones.part(bones.get(name));
			if (bone != null && bone.isEmpty()) wanted.put("EMF_" + name + "2", name);
		}
		if (wanted.isEmpty()) return List.of();
		Map<String, ModelPart> packParts = new HashMap<>();
		root.getAllParts().forEach(part -> {
			if (part instanceof EMFModelPartCustom custom && wanted.containsKey(custom.id)) packParts.putIfAbsent(wanted.get(custom.id), part);
		});
		List<StandIn> found = new ArrayList<>();
		for (String name : wanted.values()) {
			ModelPart bone = ModelPartBones.part(bones.get(name));
			ModelPart part = packParts.get(name);
			// skeletons keep their head in the hat, hat keys of their own win
			if (part == null && name.equals("head") && !keyed.contains("hat")) part = ModelPartBones.part(bones.get("hat"));
			if (part == null) continue;
			List<ModelPart> from = new ArrayList<>(), parents = new ArrayList<>();
			ModelPartBones.path(root, bone, from);
			ModelPartBones.path(root, part, parents);
			if (parents.contains(bone)) continue;
			parents.remove(part);
			found.add(new StandIn(from, parents, part, ((DrawnBone) ModelPartBones.bone(part)).now(), matrix(from).invert().mul(matrix(parents))));
		}
		found.sort(Comparator.comparingInt(one -> one.parents.size()));
		return found;
	}

	static void follow(List<StandIn> standIns, List<Bone> touched) {
		for (StandIn one : standIns) {
			Matrix4f move = matrix(one.parents).invert().mul(matrix(one.bone)).mul(one.before);
			// packs hide parts with scale 0, that has no inverse
			if (!move.isFinite()) continue;
			Vector3f at = one.packed.position().div(16), turn = one.packed.rotation(), size = move.getScale(new Vector3f()).mul(one.packed.scale());
			move.transformPosition(at).mul(16);
			// scale 0 has no turn to read, it would come out NaN
			if (size.x != 0 && size.y != 0 && size.z != 0)
				move.getUnnormalizedRotation(new Quaternionf()).mul(new Quaternionf().rotationZYX(turn.z, turn.y, turn.x)).getEulerAnglesZYX(turn);
			ModelPart part = one.part;
			ModelAnimator.touch(part, touched);
			part.setPos(at.x, at.y, at.z);
			part.setRotation(turn.x, turn.y, turn.z);
			part.xScale = size.x;
			part.yScale = size.y;
			part.zScale = size.z;
		}
	}

	private static Matrix4f matrix(List<ModelPart> parts) {
		PoseStack stack = new PoseStack();
		for (ModelPart part : parts) part.translateAndRotate(stack);
		return stack.last().pose();
	}

	@Nullable
	private static EMFModelPartRoot root(@Nullable Object model) {
		return model instanceof IEMFModel emf ? emf.emf$getEMFRootModel() : null;
	}

	private EmfCompat() {
	}
}
