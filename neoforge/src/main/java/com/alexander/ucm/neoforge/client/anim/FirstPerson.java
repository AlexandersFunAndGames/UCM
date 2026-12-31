package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.move.EmptyHands;
import com.alexander.ucm.neoforge.compat.firstperson.FirstPersonModCompat;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.neoforged.fml.ModList;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import javax.annotation.Nullable;

import java.util.List;
import java.util.Map;

public final class FirstPerson {
	private static final boolean FIRST_PERSON_MOD = ModList.get().isLoaded("firstperson");
	private static final boolean REAL_CAMERA = ModList.get().isLoaded("realcamera");
	private static final boolean PUNCHY = ModList.get().isLoaded("punchy");
	private static final Hand RIGHT_ARM = new Hand(), LEFT_ARM = new Hand(), RIGHT_ITEM = new Hand(), LEFT_ITEM = new Hand();
	private static final Map<String, Hand> HANDS = Map.of("right_arm", RIGHT_ARM, "left_arm", LEFT_ARM,
		"right_item", RIGHT_ITEM, "left_item", LEFT_ITEM);
	private static final Quaternionf SCRATCH = new Quaternionf();
	private static final HeldItem RIGHT_HELD = new HeldItem(), LEFT_HELD = new HeldItem();
	private static final Matrix4f LEVEL_PROJECTION = new Matrix4f(), HAND_START = new Matrix4f();
	private static float weight, offArmWeight;
	private static float bodyShare;
	private static boolean rightShown, leftShown;
	@Nullable
	public static Entity drawing;

	public static boolean on() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || !UCMClientConfig.FIRST_PERSON_MODEL.get() || !allowed(player)) return false;
		List<Playing> playing = ClientAnimations.playing(player.getId(), now(player));
		if (playing == null) return false;
		for (Playing p : playing) {
			if (p.model()) return true;
		}
		return false;
	}

	public static boolean punchy() {
		return PUNCHY && PunchyCompat.draws();
	}

	// the armor and see through passes of the same model ask again
	public static void pickArms(AbstractClientPlayer player, float partialTick) {
		rightShown = picks(player, HumanoidArm.RIGHT, partialTick);
		leftShown = picks(player, HumanoidArm.LEFT, partialTick);
	}

	public static boolean showsArm(HumanoidArm side) {
		return side == HumanoidArm.RIGHT ? rightShown : leftShown;
	}

	private static boolean picks(AbstractClientPlayer player, HumanoidArm side, float partialTick) {
		if (punchy()) return false;
		if (UCMClientConfig.FIRST_PERSON_ARMS.get()) return true;
		// a lone left arm next to a weapon without a hand on it looks broken, so only fists get arms
		if (!player.getMainHandItem().isEmpty() && !EmptyHands.has(player)) return false;
		if (player.getMainArm() != side && !player.getOffhandItem().isEmpty() && !EmptyHands.off(player)) return false;
		List<Playing> playing = ClientAnimations.playing(player.getId(), player.level().getGameTime() + (double) partialTick);
		if (playing == null) return false;
		for (Playing p : playing) {
			Animation animation = body(p, player);
			if (animation != null && animation.bones().containsKey(bone(side))) return true;
		}
		return false;
	}

	public static void posed(ArmedModel model, PoseStack pose, Hand rightItem, Hand leftItem) {
		if (punchy()) PunchyCompat.body(model, pose, rightItem, leftItem);
	}

	public static float bodyWeight() {
		if (!on() || punchy()) return 0;
		Minecraft mc = Minecraft.getInstance();
		return mc.options.hideGui ? 1 : moveWeight(mc.player);
	}

	static float moveWeight(LocalPlayer player) {
		double now = now(player);
		float sum = 0;
		for (Playing p : ClientAnimations.playing(player.getId(), now)) {
			if (p.model()) sum += p.weight(now);
		}
		// crossfading weights only add up to 1 give or take rounding
		return sum > 0.9999F ? 1 : sum;
	}

	// attacks with their own first person animation, vanilla or Punchy draws those hands
	public static float handsWeight() {
		LocalPlayer player = Minecraft.getInstance().player;
		double now = now(player);
		List<Playing> playing = ClientAnimations.playing(player.getId(), now);
		if (playing == null) return 0;
		float sum = 0;
		for (Playing p : playing) {
			if (p.firstPerson() != null && !p.model()) sum += p.weight(now);
		}
		return sum > 0.9999F ? 1 : sum;
	}

	public static float idleBob(Entity entity) {
		if (entity != drawing) return 1;
		return entity instanceof LocalPlayer player ? 1 - moveWeight(player) : 0;
	}

	private static double now(LocalPlayer player) {
		return player.level().getGameTime() + (double) Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
	}

	public static boolean allowed(LocalPlayer player) {
		Minecraft mc = Minecraft.getInstance();
		// Real Camera draws your body itself and never detaches the camera
		return !REAL_CAMERA && !(FIRST_PERSON_MOD && FirstPersonModCompat.on()) && mc.getCameraEntity() == player && !mc.gameRenderer.getMainCamera().isDetached()
			&& !player.isSpectator() && !player.isPassenger() && !player.isScoping()
			&& (player.getPose() == Pose.STANDING || player.getPose() == Pose.CROUCHING);
	}

	@Nullable
	public static Animation body(Playing p, Entity entity) {
		if (p.firstPersonOnly()) return null;
		Animation variant = entity == drawing && p.model() && p.firstPerson() != null ? ClientAnimations.animation(p.firstPerson()) : null;
		return variant == null ? p.animation() : variant;
	}

	public static void sample(LocalPlayer player, float partialTick, PoseStack pose) {
		bodyShare = bodyWeight();
		HAND_START.set(pose.last().pose());
		RIGHT_HELD.reached = LEFT_HELD.reached = false;
		if (bodyShare == 0 || bodyShare == 1) {
			RIGHT_HELD.lastTurn.identity();
			LEFT_HELD.lastTurn.identity();
		}
		weight = offArmWeight = 0;
		double now = player.level().getGameTime() + (double) partialTick;
		List<Playing> playing = ClientAnimations.playing(player.getId(), now);
		if (playing == null) {
			HANDS.values().forEach(Hand::restore);
			return;
		}
		ModelAnimator.poseHands(player, playing, now, partialTick, HANDS, p -> p.firstPerson() == null || p.model() ? null : ClientAnimations.animation(p.firstPerson()));
		for (Playing p : playing) {
			if (p.firstPerson() == null || p.model()) continue;
			weight = Math.max(weight, p.weight(now));
			Animation hands = ClientAnimations.animation(p.firstPerson());
			if (hands != null && hands.bones().containsKey(bone(player.getMainArm().getOpposite()))) offArmWeight += p.weight(now);
		}
		offArmWeight = Math.min(offArmWeight, 1);
	}

	public static float weight() {
		return weight;
	}

	// only of the animations that move that arm
	public static float offArmWeight() {
		return offArmWeight;
	}

	private static String bone(HumanoidArm side) {
		return side == HumanoidArm.RIGHT ? "right_arm" : "left_arm";
	}

	public static float bodyShare() {
		return bodyShare;
	}

	public static boolean waits(ItemStack stack, HumanoidArm side) {
		return bodyShare > 0 && (stack.getItem() instanceof MapItem || stack.isEmpty() && (UCMClientConfig.FIRST_PERSON_ARMS.get() || showsArm(side) && arm(side) == null));
	}

	public static void handEvent(LocalPlayer player, InteractionHand hand, boolean canceled) {
		HeldItem held = held((hand == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.LEFT));
		held.reached = true;
		// at 1 we cancel the hand ourselves, that says nothing about other mods
		if (bodyShare < 1) held.taken = canceled;
	}

	private static HeldItem held(boolean left) {
		return left ? LEFT_HELD : RIGHT_HELD;
	}

	public static boolean holds(ItemStack stack, boolean left, PoseStack pose) {
		if (punchy()) return false;
		HeldItem held = held(left);
		if (stack.getItem() instanceof MapItem || !held.reached || held.taken) return true;
		// save these at weight 1 too, the item can switch before the fade
		LEVEL_PROJECTION.set(RenderSystem.getProjectionMatrix());
		held.body.set(RenderSystem.getModelViewMatrix()).mul(pose.last().pose());
		return bodyWeight() == 1;
	}

	public static void blend(LivingEntity holder, ItemStack stack, ItemDisplayContext context, boolean left, PoseStack pose) {
		if (bodyShare == 0) return;
		HeldItem held = held(left);
		Matrix4f display = display(holder, stack, context, left);
		Matrix4f hand = HAND_START.invert(new Matrix4f()).mul(pose.last().pose()).mul(display);
		ItemDisplayContext thirdPerson = left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
		Matrix4f body = held.body.mul(display(holder, stack, thirdPerson, left), new Matrix4f());
		Matrix4f item = held.between(hand, body, bodyShare).mul(display.invert());
		if (!item.isFinite()) return;
		Matrix4f view = RenderSystem.getModelViewMatrix();
		Matrix4f back = view.invert(new Matrix4f());
		// hands have their own fov, and view bobbing is in their pose, not the projection
		Matrix4f lens = RenderSystem.getProjectionMatrix().invert(new Matrix4f()).mul(LEVEL_PROJECTION);
		view.mul(HAND_START, new Matrix4f()).lerp(lens, bodyShare, lens);
		pose.setIdentity();
		pose.mulPose(back.mul(item, new Matrix4f()));
		// lens only goes on the position matrix, it would bend the normals
		pose.last().pose().set(back).mul(lens).mul(item);
	}

	static Matrix4f display(LivingEntity holder, ItemStack stack, ItemDisplayContext context, boolean left) {
		PoseStack pose = new PoseStack();
		BakedModel model = Minecraft.getInstance().getItemRenderer().getModel(stack, holder.level(), holder, holder.getId() + context.ordinal());
		model.applyTransform(context, pose, left);
		return pose.last().pose();
	}

	@Nullable
	public static Hand arm(HumanoidArm side) {
		Hand hand = side == HumanoidArm.RIGHT ? RIGHT_ARM : LEFT_ARM;
		return hand.posed ? hand : null;
	}

	@Nullable
	public static Hand item(HumanoidArm side) {
		Hand hand = side == HumanoidArm.RIGHT ? RIGHT_ITEM : LEFT_ITEM;
		return hand.posed ? hand : null;
	}

	// values are in ModelPart space, first person space is that turned 180 around z
	public static final class Hand implements Bone {
		public final Vector3f rotation = new Vector3f();
		public final Vector3f position = new Vector3f();
		public final Vector3f scale = new Vector3f(1, 1, 1);
		private boolean posed;

		public void shoulder(PoseStack pose, HumanoidArm side) {
			transform(pose, side == HumanoidArm.RIGHT ? 0.375F : -0.375F, -0.25F, 0);
		}

		public void grip(PoseStack pose, HumanoidArm side) {
			float x = side == HumanoidArm.RIGHT ? -1 / 16F : 1 / 16F;
			pose.translate(x + position.x / 16, 0.625F + position.y / 16, -0.125F + position.z / 16);
			pose.mulPose(SCRATCH.rotationZYX(rotation.z, rotation.y, rotation.x));
			pose.scale(scale.x, scale.y, scale.z);
			pose.translate(-x, -0.625F, 0.125F);
		}

		public boolean posed() {
			return posed;
		}

		public void transform(PoseStack pose, float pivotX, float pivotY, float pivotZ) {
			pose.translate(pivotX - position.x / 16, pivotY - position.y / 16, pivotZ + position.z / 16);
			pose.mulPose(SCRATCH.rotationZYX(rotation.z, -rotation.y, -rotation.x));
			pose.scale(scale.x, scale.y, scale.z);
			pose.translate(-pivotX, -pivotY, -pivotZ);
		}

		@Override
		public void save() {
			posed = true;
		}

		@Override
		public void restore() {
			posed = false;
			rotation.zero();
			position.zero();
			scale.set(1);
		}

		@Override
		public void add(int channel, float x, float y, float z) {
			vector(channel).add(x, y, z);
		}

		@Override
		public void blend(int channel, float x, float y, float z, float weight) {
			Vector3f v = vector(channel);
			v.set(Mth.lerp(weight, v.x, x), Mth.lerp(weight, v.y, y), Mth.lerp(weight, v.z, z));
		}

		private Vector3f vector(int channel) {
			return switch (channel) {
				case ROTATION -> rotation;
				case POSITION -> position;
				default -> scale;
			};
		}
	}

	private FirstPerson() {
	}
}
