package com.alexander.ucm.neoforge.client.move;

import com.alexander.ucm.Constants;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.LockOn;
import com.alexander.ucm.neoforge.LockOnPayload;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.UCMConfig;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.function.Predicate;

public final class LocalLock {
	public static final KeyMapping KEY = new KeyMapping("key.ucm.lock_on", InputConstants.UNKNOWN.getValue(), "key.categories.ucm");
	private static final ResourceLocation MARKER = Constants.id("textures/gui/lock_on.png");
	// half its height, for a target one block away
	private static final float SIZE = 0.035F;
	// degrees in about a tenth of a second
	private static final float FLICK = 20;
	private static boolean held;
	private static LockOn replaced = LockOn.NONE;
	// where the last frame left the view, NaN while something else turns it
	private static float yaw = Float.NaN;
	private static float pitch;
	private static float flick;
	private static boolean flicked;
	private static long turnedAt;

	public static boolean locked() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player != null && LockOn.target(player) != null;
	}

	public static void tick() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) return;
		// holding the key repeats the click
		boolean clicked = false;
		while (KEY.consumeClick()) clicked = true;
		boolean pressed = clicked && !held;
		held = KEY.isDown();
		LockOn lock = LockOn.of(player);
		if (pressed && LockOn.target(player) != null) {
			PacketDistributor.sendToServer(new LockOnPayload(LockOn.NOBODY));
		} else if (pressed) {
			ask(player, LockOn.CONE, e -> true);
		} else if (lock.lost() && lock != replaced) {
			replaced = lock;
			if (UCMClientConfig.LOCK_ON_NEXT.get()) ask(player, LockOn.CONE, e -> e.getId() != lock.target());
		}
	}

	private static void ask(LocalPlayer player, float cone, Predicate<LivingEntity> wanted) {
		Minecraft mc = Minecraft.getInstance();
		// shoulder surfing can look somewhere else than the player
		Vec3 view = mc.options.getCameraType().isMirrored() ? player.getViewVector(1) : new Vec3(mc.gameRenderer.getMainCamera().getLookVector());
		LivingEntity target = Hits.facing(player, view, UCMConfig.LOCK_ON_RANGE.get(), cone, wanted);
		if (target != null) PacketDistributor.sendToServer(new LockOnPayload(target.getId()));
	}

	public static void turn(float partial) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		long now = Util.getNanos();
		float seconds = Math.min((now - turnedAt) / 1.0E9F, 0.1F);
		turnedAt = now;
		LivingEntity target = player == null ? null : LockOn.target(player);
		if (target == null || mc.isPaused() || mc.getCameraEntity() != player || LocalRows.out && LocalRows.locked) {
			yaw = Float.NaN;
			flick = 0;
			return;
		}
		if (Float.isNaN(yaw)) {
			yaw = player.getYRot();
			pitch = player.getXRot();
		}
		flick = flick * (float) Math.exp(-seconds * 10) + Mth.wrapDegrees(player.getYRot() - yaw);
		player.setYRot(yaw);
		player.setXRot(pitch);
		if (Math.abs(flick) < FLICK / 4) flicked = false;
		if (!flicked && Math.abs(flick) > FLICK) {
			flicked = true;
			float from = yawTo(player, target), side = Math.signum(flick);
			ask(player, LockOn.CONE * 2, e -> e != target && Mth.wrapDegrees(yawTo(player, e) - from) * side > 0);
		}

		Vec3 to = middle(target, partial).subtract(player.getEyePosition(partial));
		double flat = to.horizontalDistance();
		float share = 1 - (float) Math.exp(-UCMClientConfig.LOCK_ON_TURN.get() * seconds);
		// right above or below there's no way to face
		if (flat > 0.3) yaw += Mth.wrapDegrees((float) (Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG) - yaw) * share;
		pitch += ((float) (-Mth.atan2(to.y, flat) * Mth.RAD_TO_DEG) - pitch) * share;
		player.setYRot(yaw);
		player.setXRot(pitch);
	}

	private static float yawTo(LocalPlayer player, LivingEntity target) {
		return (float) (Mth.atan2(player.getX() - target.getX(), target.getZ() - player.getZ()) * Mth.RAD_TO_DEG);
	}

	private static Vec3 middle(LivingEntity target, float partial) {
		return target.getPosition(partial).add(0, target.getBbHeight() / 2, 0);
	}

	public static void draw(RenderLevelStageEvent event) {
		Minecraft mc = Minecraft.getInstance();
		LivingEntity target = LockOn.target(mc.player);
		if (target == null || mc.options.hideGui) return;
		Camera camera = event.getCamera();
		Vec3 at = middle(target, event.getPartialTick().getGameTimeDeltaPartialTick(false)).subtract(camera.getPosition());
		float scale = (float) at.dot(new Vec3(camera.getLookVector())) * SIZE;
		if (scale <= 0) return;
		PoseStack pose = event.getPoseStack();
		pose.pushPose();
		pose.translate(at.x, at.y, at.z);
		pose.mulPose(camera.rotation());
		pose.scale(scale, scale, scale);
		RenderType type = RenderType.textSeeThrough(MARKER);
		MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
		VertexConsumer buffer = buffers.getBuffer(type);
		corner(buffer, pose.last(), -1, -1);
		corner(buffer, pose.last(), 1, -1);
		corner(buffer, pose.last(), 1, 1);
		corner(buffer, pose.last(), -1, 1);
		// see through types leave the depth test as it is, particles leave it on
		RenderSystem.disableDepthTest();
		buffers.endBatch(type);
		RenderSystem.enableDepthTest();
		pose.popPose();
	}

	private static void corner(VertexConsumer buffer, PoseStack.Pose pose, int x, int y) {
		buffer.addVertex(pose, x, y, 0).setColor(-1).setUv((x + 1) / 2F, (1 - y) / 2F).setLight(LightTexture.FULL_BRIGHT);
	}

	private LocalLock() {
	}
}
