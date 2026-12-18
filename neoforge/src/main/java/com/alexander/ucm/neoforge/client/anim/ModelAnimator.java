package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.anim.molang.MolangContext;
import com.google.common.collect.MapMaker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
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
import java.util.function.Function;

public final class ModelAnimator {
	private static final List<BoneAdapter> ADAPTERS = List.of(new ModelPartBones(), new FieldBones(), new MethodBones());
	private static final Map<Object, Map<String, Bone>> BONES = new MapMaker().weakKeys().makeMap();
	private static final Map<EntityType<?>, Set<ResourceLocation>> WARNED = new HashMap<>();
	private static final Vector3f VALUE = new Vector3f();
	private static final Set<String> ITEMS = Set.of("right_item", "left_item");
	private static final MolangContext MOLANG = new MolangContext();
	@Nullable
	private static Draw drawing;

	public record Draw(List<Playing> playing, Entity entity, float partialTick, float at) {
	}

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
		molang(entity, partialTick);
		Map<String, Bone> bones = bones(model);
		List<Bone> touched = new ArrayList<>();
		for (Playing p : playing) {
			if (p.firstPersonOnly()) continue;
			Animation animation = p.animation();
			float seconds = p.seconds(now);
			float weight = p.weight(now);
			for (Map.Entry<String, Animation.Bone> entry : animation.bones().entrySet()) {
				Bone bone = bones.get(entry.getKey());
				if (bone == null) {
					if (!ITEMS.contains(entry.getKey())) warn(entity, model, bones, animation);
					continue;
				}
				if (!touched.contains(bone)) {
					bone.save();
					touched.add(bone);
				}
				apply(bone, entry.getValue(), seconds, weight, animation.override());
			}
		}
		if (model instanceof PlayerModel<?> player) outerLayers(player, touched);
		MOLANG.entity = null;
		return touched;
	}

	static void outerLayers(PlayerModel<?> model, List<Bone> touched) {
		outerLayer(model.rightArm, model.rightSleeve, touched);
		outerLayer(model.leftArm, model.leftSleeve, touched);
		outerLayer(model.rightLeg, model.rightPants, touched);
		outerLayer(model.leftLeg, model.leftPants, touched);
		outerLayer(model.body, model.jacket, touched);
		outerLayer(model.head, model.hat, touched);
	}

	private static void outerLayer(ModelPart inner, ModelPart outer, List<Bone> touched) {
		if (!touches(touched, inner) || touches(touched, outer)) return;
		Bone bone = ModelPartBones.bone(outer);
		bone.save();
		touched.add(bone);
		outer.copyFrom(inner);
	}

	private static boolean touches(List<Bone> touched, ModelPart part) {
		for (Bone bone : touched) {
			if (ModelPartBones.part(bone) == part) return true;
		}
		return false;
	}

	@Nullable
	public static Draw beginDraw(Entity entity, float partialTick) {
		Draw outer = drawing;
		float at = entity.level().getGameTime() + partialTick;
		List<Playing> playing = ClientAnimations.playing(entity.getId(), at);
		drawing = playing == null ? null : new Draw(playing, entity, partialTick, at);
		return outer;
	}

	public static void endDraw(@Nullable Draw outer) {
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
		for (Playing p : drawing.playing()) {
			if (p.firstPersonOnly()) continue;
			Animation.Bone keys = p.animation().bones().get(name);
			if (keys == null) continue;
			if (bone == null) {
				bone = baked.ucm$bone();
				bone.save();
				molang(drawing.entity(), drawing.partialTick());
			}
			apply(bone, keys, p.seconds(drawing.at()), p.weight(drawing.at()), p.animation().override());
		}
		MOLANG.entity = null;
		return bone;
	}

	public static void hands(Entity entity, float partialTick, Map<String, ? extends Bone> hands, Function<Playing, Animation> source) {
		hands.values().forEach(Bone::restore);
		float now = entity.level().getGameTime() + partialTick;
		List<Playing> playing = ClientAnimations.playing(entity.getId(), now);
		if (playing == null) return;
		molang(entity, partialTick);
		for (Playing p : playing) {
			Animation animation = source.apply(p);
			if (animation == null) continue;
			float seconds = p.seconds(animation, now);
			float weight = p.weight(now);
			animation.bones().forEach((name, keys) -> {
				Bone hand = hands.get(name);
				if (hand == null) return;
				hand.save();
				apply(hand, keys, seconds, weight, animation.override());
			});
		}
		MOLANG.entity = null;
	}

	private static void apply(Bone bone, Animation.Bone keys, float seconds, float weight, boolean override) {
		apply(bone, Bone.ROTATION, keys.rotation(), seconds, weight, override);
		apply(bone, Bone.POSITION, keys.position(), seconds, weight, override);
		apply(bone, Bone.SCALE, keys.scale(), seconds, weight, override);
	}

	private static void apply(Bone bone, int channel, @Nullable Animation.Channel keys, float seconds, float weight, boolean override) {
		if (keys == null) return;
		keys.sample(seconds, MOLANG, VALUE);
		if (override) bone.blend(channel, VALUE.x, VALUE.y, VALUE.z, weight);
		else if (channel == Bone.SCALE) bone.add(channel, (VALUE.x - 1) * weight, (VALUE.y - 1) * weight, (VALUE.z - 1) * weight);
		else bone.add(channel, VALUE.x * weight, VALUE.y * weight, VALUE.z * weight);
	}

	private static void molang(Entity entity, float partialTick) {
		MOLANG.entity = entity;
		MOLANG.partialTick = partialTick;
		MOLANG.deltaTime = Minecraft.getInstance().getTimer().getRealtimeDeltaTicks() / 20;
	}

	public static void restore(@Nullable List<Bone> touched) {
		if (touched == null) return;
		for (Bone bone : touched) bone.restore();
	}

	private static void warn(Entity entity, Object model, Map<String, Bone> bones, Animation animation) {
		if (!WARNED.computeIfAbsent(entity.getType(), type -> new HashSet<>()).add(animation.id())) return;
		List<String> missing = animation.bones().keySet().stream().filter(name -> !bones.containsKey(name) && !ITEMS.contains(name)).toList();
		Constants.LOGGER.warn("Animation {} skips bones {}, {} ({}) doesn't have them", animation.id(), missing, EntityType.getKey(entity.getType()), model.getClass().getSimpleName());
	}

	private ModelAnimator() {
	}
}
