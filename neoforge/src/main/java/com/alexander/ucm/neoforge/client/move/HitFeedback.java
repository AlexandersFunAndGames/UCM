package com.alexander.ucm.neoforge.client.move;

import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.CameraKicks;
import com.alexander.ucm.neoforge.client.EffectStage;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Vector3f;

public final class HitFeedback {
	private static final CameraKicks KICKS = EffectStage.GAME.kicks;

	public static void interrupted(int freeze, float strength) {
		if (freeze > 0 && UCMClientConfig.HIT_FREEZE.get()) ClientAnimations.freeze(Minecraft.getInstance().player.getId(), KICKS.now, freeze);
		KICKS.shake(strength);
	}

	public static void camera(ViewportEvent.ComputeCameraAngles event) {
		Minecraft mc = Minecraft.getInstance();
		double now = mc.level.getGameTime() + event.getPartialTick();
		if (now < KICKS.now - 1) {
			KICKS.clear();
			ClientAnimations.thaw(mc.player.getId());
		}
		KICKS.now = now;
		Vector3f turn = KICKS.turn(now);
		event.setPitch(event.getPitch() + turn.x);
		event.setYaw(event.getYaw() + turn.y);
		event.setRoll(event.getRoll() + turn.z);
	}

	public static void fov(ViewportEvent.ComputeFov event) {
		// the hand has its own fov
		if (!event.usedConfiguredFov()) return;
		event.setFOV(KICKS.fov(event.getFOV(), Minecraft.getInstance().level.getGameTime() + event.getPartialTick()));
	}

	static void reset() {
		KICKS.now = 0;
		KICKS.clear();
	}

	private HitFeedback() {
	}
}
