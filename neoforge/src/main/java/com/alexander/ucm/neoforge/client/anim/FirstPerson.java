package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import javax.annotation.Nullable;

import java.util.List;
import java.util.Map;

public final class FirstPerson {
	private static final boolean FIRST_PERSON_MOD = ModList.get().isLoaded("firstperson");
	private static final Hand RIGHT_ARM = new Hand(), LEFT_ARM = new Hand(), RIGHT_ITEM = new Hand(), LEFT_ITEM = new Hand();
	private static final Map<String, Hand> HANDS = Map.of("right_arm", RIGHT_ARM, "left_arm", LEFT_ARM, "right_item", RIGHT_ITEM, "left_item", LEFT_ITEM);
	private static final Quaternionf SCRATCH = new Quaternionf();
	private static float weight;
	@Nullable
	public static Entity drawing;
	@Nullable
	public static ItemStack held;

	public static boolean on() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || !UCMClientConfig.FIRST_PERSON_MODEL.get() || !allowed(player)) return false;
		List<Playing> playing = ClientAnimations.playing(player.getId(), player.level().getGameTime() + mc.getTimer().getGameTimeDeltaPartialTick(true));
		if (playing == null) return false;
		for (Playing p : playing) {
			if (p.model()) return true;
		}
		return false;
	}

	public static boolean allowed(LocalPlayer player) {
		Minecraft mc = Minecraft.getInstance();
		return !FIRST_PERSON_MOD && mc.getCameraEntity() == player && !mc.gameRenderer.getMainCamera().isDetached() && !player.isSpectator() && !player.isPassenger() && !player.isScoping()
			&& (player.getPose() == Pose.STANDING || player.getPose() == Pose.CROUCHING);
	}

	@Nullable
	public static Animation body(Playing p, Entity entity) {
		if (p.firstPersonOnly()) return null;
		Animation own = entity == drawing && p.model() && p.firstPerson() != null ? ClientAnimations.animation(p.firstPerson()) : null;
		return own == null ? p.animation() : own;
	}

	public static void sample(LocalPlayer player, float partialTick) {
		ModelAnimator.hands(player, partialTick, HANDS, p -> p.firstPerson() == null || p.model() ? null : ClientAnimations.animation(p.firstPerson()));
		weight = 0;
		float now = player.level().getGameTime() + partialTick;
		List<Playing> playing = ClientAnimations.playing(player.getId(), now);
		if (playing == null) return;
		for (Playing p : playing) {
			if (p.firstPerson() != null && !p.model()) weight = Math.max(weight, p.weight(now));
		}
	}

	public static float weight() {
		return weight;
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
