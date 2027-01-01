package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.neoforge.UCMClientConfig;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

// what hits and camera layers do to the view of whoever looks at a stage
public final class CameraKicks {
	private static final float KICK = 0.6F, FADE = 5;
	private static final Kick NONE = new Kick(0, 0, 0, 0);
	// new ones start here, in ticks
	public double now;
	private Kick shake = NONE, punch = NONE, zoom = NONE;

	public void shake(float strength) {
		shake = stronger(shake, new Kick(strength, strength, now, FADE));
	}

	void punch(float pitch, float yaw, float ticks) {
		punch = stronger(punch, new Kick(pitch, yaw, now, ticks));
	}

	void zoom(float fov, float ticks) {
		zoom = stronger(zoom, new Kick(fov, 0, now, ticks));
	}

	private Kick stronger(Kick old, Kick kick) {
		return Mth.length(kick.x, kick.y) >= Mth.length(old.x, old.y) * old.left(now) ? kick : old;
	}

	// pitch, yaw and roll in degrees
	public Vector3f turn(double time) {
		float scale = UCMClientConfig.HIT_SHAKE.get().floatValue();
		float shaken = shake.x * shake.left(time) * KICK * scale, turned = punch.left(time) * scale;
		return new Vector3f(shaken + punch.x * turned, punch.y * turned, shaken);
	}

	public double fov(double fov, double time) {
		// past 180 the world flips
		return Math.min(170, fov * (1 + zoom.x * zoom.left(time) * UCMClientConfig.FOV_KICK.get()));
	}

	public void clear() {
		shake = punch = zoom = NONE;
	}

	private record Kick(float x, float y, double at, float ticks) {
		private float left(double now) {
			float past = (float) Math.max(0, now - at) / ticks;
			return past < 1 ? (1 - past) * (1 - past) : 0;
		}
	}
}
