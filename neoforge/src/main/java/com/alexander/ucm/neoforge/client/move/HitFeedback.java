package com.alexander.ucm.neoforge.client.move;

import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ViewportEvent;

public final class HitFeedback {
	private static final float KICK = 0.6F, FADE = 5;
	private static double drawn, kicked;
	private static float kick;

	public static void hit(int freeze, float shake) {
		feel(Minecraft.getInstance().level.getGameTime() + 1, freeze, shake);
	}

	public static void interrupted(int freeze, float shake) {
		feel(drawn, freeze, shake);
	}

	private static void feel(double at, int freeze, float shake) {
		if (freeze > 0 && UCMClientConfig.HIT_FREEZE.get()) ClientAnimations.freeze(Minecraft.getInstance().player.getId(), at, freeze);
		if (shake > 0 && UCMClientConfig.HIT_SHAKE.get() > 0 && shake >= left(at)) {
			kick = shake;
			kicked = at;
		}
	}

	public static void camera(ViewportEvent.ComputeCameraAngles event) {
		Minecraft mc = Minecraft.getInstance();
		double now = mc.level.getGameTime() + event.getPartialTick();
		if (now < drawn - 1) {
			kick = 0;
			ClientAnimations.thaw(mc.player.getId());
		}
		drawn = now;
		float angle = left(now) * KICK * UCMClientConfig.HIT_SHAKE.get().floatValue();
		if (angle == 0) return;
		event.setPitch(event.getPitch() + angle);
		event.setRoll(event.getRoll() + angle);
	}

	private static float left(double now) {
		float past = (float) Math.max(0, now - kicked) / FADE;
		return past < 1 ? kick * (1 - past) * (1 - past) : 0;
	}

	static void reset() {
		drawn = kicked = 0;
		kick = 0;
	}

	private HitFeedback() {
	}
}
