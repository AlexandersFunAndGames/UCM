package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.anim.molang.MolangContext;
import com.alexander.ucm.neoforge.client.EffectStage;
import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.ModList;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

public final class ModelAnimator {
	private static final boolean EMF = ModList.get().isLoaded("entity_model_features");
	private static final List<BoneAdapter> ADAPTERS = List.of(new ModelPartBones(), new FieldBones(), new MethodBones());
	private static final Map<Object, Map<String, Bone>> BONES = new MapMaker().weakKeys().makeMap();
	private static final Map<EntityType<?>, Set<ResourceLocation>> WARNED = new HashMap<>();
	private static final Vector3f VALUE = new Vector3f();
	private static final List<BakedPart> POSED_PARTS = new ArrayList<>();
	public static final Set<String> ITEMS = Set.of("right_item", "left_item");
	static final Map<String, String> OUTER = Map.of("right_sleeve", "right_arm", "left_sleeve", "left_arm",
		"right_pants", "right_leg", "left_pants", "left_leg", "jacket", "body", "hat", "head");
	private static final List<String> FOLDING = List.of("arms", "right_arm", "left_arm");
	private static final List<String> ARMS = List.of("right_arm", "left_arm", "right_item", "left_item");
	private static final MolangContext MOLANG = new MolangContext();
	@Nullable
	private static Draw drawing;
	@Nullable
	private static Entity leaning;
	private static float leanAngle, hipY, hipZ;
	private static boolean armsOut;
	@Nullable
	private static Entity showing;
	@Nullable
	static Object followed;
	@Nullable
	private static Object posed;
	public static boolean preview;

	public record Draw(List<Playing> playing, Entity entity, float partialTick, double at) {
	}

	public static Map<String, Bone> bones(Object model) {
		// never cache ModelParts, their bones reference them and the weak key would stay
		return model instanceof ModelPart ? resolve(model) : BONES.computeIfAbsent(model, ModelAnimator::resolve);
	}

	// citadel boxes point back at their model, so the weak keys never go on their own
	public static void forget() {
		BONES.clear();
	}

	private static Map<String, Bone> resolve(Object model) {
		// keep discovery order, the first name of a part is the familiar one
		Map<String, Bone> bones = new LinkedHashMap<>();
		for (BoneAdapter adapter : ADAPTERS) {
			Map<String, Bone> found = adapter.bones(model);
			if (found != null) found.forEach(bones::putIfAbsent);
		}
		return bones;
	}

	// emf waits for the first draw and would put the pack's pose over ours
	private static void packPose(Object model) {
		if (EMF) EmfCompat.animate(model);
	}

	@Nullable
	public static List<Bone> apply(Object model, Entity entity, float partialTick) {
		posed = model;
		packPose(model);
		List<Bone> copied = RecordedCopies.takeTouched();
		MobPose.start(model, entity);
		EffectStage.drawing.anchors.posed(model, entity);
		double now = entity.level().getGameTime() + (double) partialTick;
		List<Playing> playing = ClientAnimations.playing(entity.getId(), now);
		copied = DraggedWeapon.arm(model, entity, playing != null, copied);
		return playing == null ? copied : pose(model, entity, playing, now, partialTick, copied == null ? new ArrayList<>() : copied);
	}

	// now is game time plus partial tick
	public static List<Bone> pose(Object model, Entity entity, List<Playing> playing, double now, float partialTick, List<Bone> touched) {
		molang(entity, partialTick);
		List<EmfCompat.StandIn> standIns = EMF ? EmfCompat.standIns(model, playing) : List.of();
		float lean = 0;
		if (ClientAnimations.previewsCopy(playing)) {
			bones(model).values().forEach(bone -> rest(bone, touched));
			MobPose.before(model);
		}
		for (Playing p : playing) {
			if (ClientAnimations.edits(p)) MobPose.under(model);
			Animation animation = FirstPerson.body(p, entity);
			if (animation == null) continue;
			float seconds = p.seconds(animation, now);
			float weight = p.weight(now);
			if ((p.move() || p.number() == Playing.CHARGING) && p.lean()) lean = Math.max(lean, weight);
			MOLANG.values = p.values(now);
			add(model, entity, animation, seconds, weight, touched);
		}
		Map<String, Bone> bones = bones(model);
		if (foldsArms(bones) && needsArms(playing)) {
			for (String name : FOLDING) touch(bones.get(name), touched);
			unfold(bones);
			if (followed == null) armsOut = true;
		}
		if (model instanceof PlayerModel<?> player) {
			leaning = lean > 0 && leans(entity) ? entity : null;
			if (leaning != null) lean(player, entity.getViewXRot(partialTick) * Mth.DEG_TO_RAD * lean, touched);
			outerLayers(player, touched);
		}
		if (!standIns.isEmpty()) EmfCompat.follow(standIns, touched);
		molangDone();
		return touched;
	}

	// illagers have a third folded arms part and show it or the other two, modded copies too
	private static boolean foldsArms(Map<String, Bone> bones) {
		ModelPart folded = ModelPartBones.part(bones.get("arms"));
		ModelPart right = ModelPartBones.part(bones.get("right_arm")), left = ModelPartBones.part(bones.get("left_arm"));
		return folded != null && right != null && left != null && folded.visible != right.visible && left.visible == right.visible;
	}

	private static boolean needsArms(List<Playing> playing) {
		for (Playing p : playing) {
			Map<String, Animation.Bone> keyed = p.animation().bones();
			if (ClientAnimations.edits(p) && !keyed.containsKey("arms")) return true;
			for (String arm : ARMS) if (keyed.containsKey(arm)) return true;
		}
		return false;
	}

	private static void unfold(Map<String, Bone> bones) {
		for (String name : FOLDING) ModelPartBones.part(bones.get(name)).visible = !name.equals("arms");
	}

	public static boolean armsOut(boolean out) {
		boolean previous = armsOut;
		armsOut = out;
		return previous;
	}

	public static void beginItem(Entity entity) {
		showing = armsOut ? entity : null;
	}

	public static void endItem() {
		showing = null;
	}

	// identity check, the server's copy of the mob never matches
	public static boolean showsItem(Object mob) {
		return mob == showing;
	}

	// only call between molang() and molangDone()
	static void add(Object model, Entity entity, Animation animation, float seconds, float weight, List<Bone> touched) {
		Map<String, Bone> bones = bones(model);
		for (Map.Entry<String, Animation.Bone> entry : animation.bones().entrySet()) {
			Bone bone = bones.get(entry.getKey());
			if (bone == null) {
				if (!ITEMS.contains(entry.getKey())) warn(entity, model, bones, animation);
				continue;
			}
			touch(bone, touched);
			apply(bone, entry.getValue(), seconds, weight, animation.overrides(entry.getKey()));
		}
	}

	private static void rest(Bone bone, List<Bone> touched) {
		touch(bone, touched);
		bone.blend(Bone.ROTATION, 0, 0, 0, 1);
		bone.blend(Bone.POSITION, 0, 0, 0, 1);
		bone.blend(Bone.SCALE, 1, 1, 1, 1);
	}

	private static boolean leans(Entity entity) {
		Minecraft mc = Minecraft.getInstance();
		return !preview && (entity != mc.getCameraEntity() || mc.gameRenderer.getMainCamera().isDetached());
	}

	private static void lean(PlayerModel<?> model, float pitch, List<Bone> touched) {
		float lean = pitch * 0.75F;
		ModelPart body = model.body;
		leanAngle = lean;
		hipY = body.y + Mth.cos(body.xRot) * 12;
		hipZ = body.z + Mth.sin(body.xRot) * 12;
		float cos = Mth.cos(lean), sin = Mth.sin(lean);
		around(body, hipY, hipZ, cos, sin, touched);
		around(model.head, hipY, hipZ, cos, sin, touched);
		around(model.rightArm, hipY, hipZ, cos, sin, touched);
		around(model.leftArm, hipY, hipZ, cos, sin, touched);
		body.xRot += lean;
		model.rightArm.xRot += pitch;
		model.leftArm.xRot += pitch;
	}

	private static void around(ModelPart part, float y, float z, float cos, float sin, List<Bone> touched) {
		touch(part, touched);
		float dy = part.y - y, dz = part.z - z;
		part.y = y + dy * cos - dz * sin;
		part.z = z + dy * sin + dz * cos;
	}

	public static void followLean(PoseStack pose, Entity entity) {
		if (entity != leaning) return;
		pose.translate(0, hipY / 16, hipZ / 16);
		pose.mulPose(Axis.XP.rotation(leanAngle));
		pose.translate(0, -hipY / 16, -hipZ / 16);
	}

	static void touch(ModelPart part, List<Bone> touched) {
		if (!touches(touched, part)) touch(ModelPartBones.bone(part), touched);
	}

	private static void touch(Bone bone, List<Bone> touched) {
		if (touched.contains(bone)) return;
		bone.save();
		touched.add(bone);
	}

	// setupAnim copied to the outer layers before we moved the inner parts, copy again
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
		touch(outer, touched);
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
		Draw previous = drawing;
		double at = entity.level().getGameTime() + (double) partialTick;
		List<Playing> playing = ClientAnimations.playing(entity.getId(), at);
		drawing = playing == null ? null : new Draw(playing, entity, partialTick, at);
		return previous;
	}

	public static void endDraw(@Nullable Draw previous) {
		drawing = previous;
		// a mod that cancels ModelPart.render skips the put back
		POSED_PARTS.forEach(BakedPart::ucm$unpose);
		POSED_PARTS.clear();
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
		MobPose.start(baked.ucm$root(), drawing.entity());
		MobPose.before(part);
		Bone bone = null;
		for (Playing p : drawing.playing()) {
			if (p.firstPersonOnly()) continue;
			if (ClientAnimations.edits(p)) MobPose.under(part);
			Animation.Bone keys = p.animation().bones().get(name);
			if (keys == null) continue;
			if (bone == null) {
				bone = baked.ucm$bone();
				bone.save();
				POSED_PARTS.add(baked);
				molang(drawing.entity(), drawing.partialTick());
			}
			MOLANG.values = p.values(drawing.at());
			apply(bone, keys, p.seconds(drawing.at()), p.weight(drawing.at()), p.animation().overrides(name));
		}
		MOLANG.entity = null;
		return bone;
	}

	public static void hands(Entity entity, float partialTick, Map<String, ? extends Bone> hands, Function<Playing, Animation> source) {
		double now = entity.level().getGameTime() + (double) partialTick;
		List<Playing> playing = ClientAnimations.playing(entity.getId(), now);
		if (playing == null) hands.values().forEach(Bone::restore);
		else poseHands(entity, playing, now, partialTick, hands, source);
	}

	public static void poseHands(Entity entity, List<Playing> playing, double now, float partialTick, Map<String, ? extends Bone> hands,
								 Function<Playing, Animation> source) {
		hands.values().forEach(Bone::restore);
		molang(entity, partialTick);
		for (Playing p : playing) {
			Animation animation = source.apply(p);
			if (animation == null) continue;
			float seconds = p.seconds(animation, now);
			float weight = p.weight(now);
			MOLANG.values = p.values(now);
			animation.bones().forEach((name, keys) -> {
				Bone hand = hands.get(name);
				if (hand == null) return;
				hand.save();
				apply(hand, keys, seconds, weight, animation.overrides(name));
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

	static void molang(Entity entity, float partialTick) {
		MOLANG.entity = entity;
		MOLANG.partialTick = partialTick;
		MOLANG.values = Map.of();
		MOLANG.tests = ClientAnimations.tests();
		MOLANG.deltaTime = Minecraft.getInstance().getTimer().getRealtimeDeltaTicks() / 20;
	}

	static void molangDone() {
		MOLANG.entity = null;
	}

	@Nullable
	public static Object follow(@Nullable Object model) {
		Object previous = followed;
		followed = model;
		return previous;
	}

	public static boolean beginCopy(Object model) {
		if (followed == null || model == followed || model == posed) return false;
		if (model.getClass() != followed.getClass()) {
			// player and piglin armor, emf would animate over what vanilla copied from the body
			if (EMF && followed instanceof HumanoidModel<?> && model instanceof HumanoidModel<?> && EmfCompat.animate(model))
				((HumanoidModel<LivingEntity>) followed).copyPropertiesTo((HumanoidModel<LivingEntity>) model);
			return false;
		}
		posed = model;
		packPose(model);
		Map<String, Bone> from = bones(followed), bones = bones(model);
		// two names can be one part, save them all before anything moves
		bones.values().forEach(Bone::save);
		bones.forEach((name, bone) -> {
			if (bone instanceof DrawnBone target && from.get(name) instanceof DrawnBone source) copy(source.now(), target);
		});
		if (armsOut) unfold(bones);
		return true;
	}

	public static void endCopy(Object model) {
		bones(model).values().forEach(Bone::restore);
		posed = null;
	}

	private static void copy(MobPose.Values values, DrawnBone bone) {
		MobPose.Values initial = bone.initial();
		Vector3f position = values.position().sub(initial.position()), rotation = values.rotation().sub(initial.rotation()), scale = values.scale();
		bone.blend(Bone.POSITION, position.x, position.y, position.z, 1);
		bone.blend(Bone.ROTATION, rotation.x, rotation.y, rotation.z, 1);
		bone.blend(Bone.SCALE, scale.x, scale.y, scale.z, 1);
	}

	public static void restore(@Nullable List<Bone> touched) {
		posed = null;
		if (touched == null) return;
		for (Bone bone : touched) bone.restore();
	}

	private static void warn(Entity entity, Object model, Map<String, Bone> bones, Animation animation) {
		if (!WARNED.computeIfAbsent(entity.getType(), type -> new HashSet<>()).add(animation.id())) return;
		List<String> missing = animation.bones().keySet().stream().filter(name -> !bones.containsKey(name) && !ITEMS.contains(name)).toList();
		Constants.LOGGER.warn("Animation {} skips bones {}, {} ({}) doesn't have them", animation.id(), missing,
			EntityType.getKey(entity.getType()), model.getClass().getSimpleName());
	}

	private ModelAnimator() {
	}
}
