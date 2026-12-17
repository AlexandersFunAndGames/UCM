package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Playing;
import com.google.common.collect.MapMaker;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ModelAnimator {
	private static final List<BoneAdapter> ADAPTERS = List.of(new ModelPartBones(), new FieldBones(), new MethodBones());
	private static final Map<Object, Map<String, Bone>> BONES = new MapMaker().weakKeys().makeMap();
	private static final Map<EntityType<?>, Set<ResourceLocation>> WARNED = new HashMap<>();
	private static final Vector3f VALUE = new Vector3f();
	@Nullable
	private static List<Playing> drawing;
	private static float drawingAt;

	public static Map<String, Bone> bones(Object model) {
		return BONES.computeIfAbsent(model, ModelAnimator::resolve);
	}

	private static Map<String, Bone> resolve(Object model) {
		Map<String, Bone> bones = new HashMap<>();
		for (BoneAdapter adapter : ADAPTERS) {
			Map<String, Bone> found = adapter.bones(model);
			if (found != null) found.forEach(bones::putIfAbsent);
		}
		return bones;
	}

	@Nullable
	public static List<Bone> apply(Object model, Entity entity, float partialTick) {
		float now = entity.level().getGameTime() + partialTick;
		List<Playing> playing = ClientAnimations.playing(entity.getId(), now);
		if (playing == null) return null;
		Map<String, Bone> bones = bones(model);
		List<Bone> touched = new ArrayList<>();
		for (Playing p : playing) {
			Animation animation = p.animation();
			float seconds = p.seconds(now);
			float weight = p.weight(now);
			for (Map.Entry<String, Animation.Bone> entry : animation.bones().entrySet()) {
				Bone bone = bones.get(entry.getKey());
				if (bone == null) {
					warn(entity, model, bones, animation);
					continue;
				}
				if (!touched.contains(bone)) {
					bone.save();
					touched.add(bone);
				}
				apply(bone, entry.getValue(), seconds, weight, animation.override());
			}
		}
		return touched;
	}

	@Nullable
	public static List<Playing> beginDraw(Entity entity, float partialTick) {
		List<Playing> outer = drawing;
		drawingAt = entity.level().getGameTime() + partialTick;
		drawing = ClientAnimations.playing(entity.getId(), drawingAt);
		return outer;
	}

	public static void endDraw(@Nullable List<Playing> outer) {
		drawing = outer;
	}

	public static void skipParts() {
		drawing = null;
	}

	@Nullable
	public static Bone pose(ModelPart part) {
		if (drawing == null) return null;
		BakedPart baked = (BakedPart) (Object) part;
		String name = baked.ucm$name();
		if (name == null) return null;
		Bone bone = null;
		for (Playing p : drawing) {
			Animation.Bone keys = p.animation().bones().get(name);
			if (keys == null) continue;
			if (bone == null) {
				bone = baked.ucm$bone();
				bone.save();
			}
			apply(bone, keys, p.seconds(drawingAt), p.weight(drawingAt), p.animation().override());
		}
		return bone;
	}

	private static void apply(Bone bone, Animation.Bone keys, float seconds, float weight, boolean override) {
		apply(bone, Bone.ROTATION, keys.rotation(), seconds, weight, override);
		apply(bone, Bone.POSITION, keys.position(), seconds, weight, override);
		apply(bone, Bone.SCALE, keys.scale(), seconds, weight, override);
	}

	private static void apply(Bone bone, int channel, @Nullable Animation.Channel keys, float seconds, float weight, boolean override) {
		if (keys == null) return;
		keys.sample(seconds, VALUE);
		if (override) bone.blend(channel, VALUE.x, VALUE.y, VALUE.z, weight);
		else if (channel == Bone.SCALE) bone.add(channel, (VALUE.x - 1) * weight, (VALUE.y - 1) * weight, (VALUE.z - 1) * weight);
		else bone.add(channel, VALUE.x * weight, VALUE.y * weight, VALUE.z * weight);
	}

	public static void restore(@Nullable List<Bone> touched) {
		if (touched == null) return;
		for (Bone bone : touched) bone.restore();
	}

	private static void warn(Entity entity, Object model, Map<String, Bone> bones, Animation animation) {
		if (!WARNED.computeIfAbsent(entity.getType(), type -> new HashSet<>()).add(animation.id())) return;
		List<String> missing = animation.bones().keySet().stream().filter(name -> !bones.containsKey(name)).toList();
		Constants.LOGGER.warn("Animation {} skips bones {}, {} ({}) doesn't have them", animation.id(), missing, EntityType.getKey(entity.getType()), model.getClass().getSimpleName());
	}

	private ModelAnimator() {
	}
}
