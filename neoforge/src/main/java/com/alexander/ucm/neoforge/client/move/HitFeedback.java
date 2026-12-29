package com.alexander.ucm.neoforge.client.move;

import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ViewportEvent;

public final class HitFeedback {
	private static final float KICK = 0.6F, FADE = 5;
	private static final Kick NONE = new Kick(0, 0, 0, 0);
	private static double drawn;
	private static Kick shake = NONE, punch = NONE, zoom = NONE;

	public static void interrupted(int freeze, float strength) {
		if (freeze > 0 && UCMClientConfig.HIT_FREEZE.get()) ClientAnimations.freeze(Minecraft.getInstance().player.getId(), drawn, freeze);
		shake = stronger(shake, new Kick(strength, strength, drawn, FADE));
	}

	public static void punch(float pitch, float yaw, float ticks) {
		punch = stronger(punch, new Kick(pitch, yaw, drawn, ticks));
	}

	public static void zoom(float fov, float ticks) {
		zoom = stronger(zoom, new Kick(fov, 0, drawn, ticks));
	}

	private static Kick stronger(Kick old, Kick kick) {
		return Mth.length(kick.x, kick.y) >= Mth.length(old.x, old.y) * old.left(drawn) ? kick : old;
	}

	public static void camera(ViewportEvent.ComputeCameraAngles event) {
		Minecraft mc = Minecraft.getInstance();
		double now = mc.level.getGameTime() + event.getPartialTick();
		if (now < drawn - 1) {
			shake = punch = zoom = NONE;
			ClientAnimations.thaw(mc.player.getId());
		}
		drawn = now;
		float scale = UCMClientConfig.HIT_SHAKE.get().floatValue();
		float shaken = shake.x * shake.left(now) * KICK * scale, turned = punch.left(now) * scale;
		event.setPitch(event.getPitch() + shaken + punch.x * turned);
		event.setYaw(event.getYaw() + punch.y * turned);
		event.setRoll(event.getRoll() + shaken);
	}

	public static void fov(ViewportEvent.ComputeFov event) {
		// the hand has its own fov
		if (!event.usedConfiguredFov()) return;
		double now = Minecraft.getInstance().level.getGameTime() + event.getPartialTick();
		// past 180 the world flips
		event.setFOV(Math.min(170, event.getFOV() * (1 + zoom.x * zoom.left(now) * UCMClientConfig.FOV_KICK.get())));
	}

	static void reset() {
		drawn = 0;
		shake = punch = zoom = NONE;
	}

	private record Kick(float x, float y, double at, float ticks) {
		private float left(double now) {
			float past = (float) Math.max(0, now - at) / ticks;
			return past < 1 ? (1 - past) * (1 - past) : 0;
		}
	}

	private HitFeedback() {
	}
}
