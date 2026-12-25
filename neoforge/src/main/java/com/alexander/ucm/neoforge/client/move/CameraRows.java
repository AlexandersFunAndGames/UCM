package com.alexander.ucm.neoforge.client.move;

import com.alexander.ucm.anim.AnimationCamera;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Vector3f;

import java.util.List;

// not mirrored for left handers, the animations aren't either
public final class CameraRows {
	private static final float EASE = 3;
	private static final Vector3f last = new Vector3f(), rest = new Vector3f();
	private static long playingKey;
	private static double drawn, changed;

	public static void camera(ViewportEvent.ComputeCameraAngles event) {
		Minecraft mc = Minecraft.getInstance();
		double now = mc.level.getGameTime() + event.getPartialTick();
		if (now < drawn - 1) reset();
		drawn = now;
		if (!UCMClientConfig.CAMERA_ANIMATIONS.get() || event.getCamera().isDetached() || event.getCamera().getEntity() != mc.player) {
			last.zero();
			rest.zero();
			return;
		}
		Vector3f angles = new Vector3f();
		long key = angles(mc.player.getId(), now, angles);
		if (key != playingKey) {
			playingKey = key;
			last.sub(angles, rest);
			changed = now;
		}
		rest.mul(Math.max(0, 1 - (float) (now - changed) / EASE), last).add(angles);
		event.setPitch(event.getPitch() + last.x);
		event.setYaw(event.getYaw() + last.y);
		event.setRoll(event.getRoll() + last.z);
	}

	private static long angles(int entity, double now, Vector3f sum) {
		List<Playing> playing = ClientAnimations.playing(entity, now);
		long key = 0;
		if (playing == null) return key;
		for (Playing p : playing) {
			List<AnimationCamera> keys = ClientAnimations.cameras(p);
			if (keys.isEmpty() || p.over(now)) continue;
			sum.add(AnimationCamera.at(keys, p.seconds(now)));
			key = 31 * (31 * key + p.start() + 1) + p.lap(now);
			// rows still coming from the server, the hash has to change when they arrive
			if (ClientAnimations.waits(p)) key = ~key;
		}
		return key;
	}

	static void reset() {
		playingKey = 0;
		drawn = changed = 0;
		last.zero();
		rest.zero();
	}

	private CameraRows() {
	}
}
