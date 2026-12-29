package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.move.HitFeedback;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

public final class HitFeel {
	public static void hitstop(EffectFile.Hitstop layer, @Nullable Entity anchor, @Nullable Entity source, float length) {
		int ticks = Math.round(length * 20);
		if (ticks == 0 || !UCMClientConfig.HIT_FREEZE.get()) return;
		double now = now();
		for (Entity entity : who(layer.who(), anchor, source)) {
			ClientAnimations.freeze(entity.getId(), now, ticks);
			PoseHold.start(entity, now, ticks, layer.jitter());
		}
	}

	public static void flash(EffectFile.Flash layer, @Nullable Entity anchor, @Nullable Entity source, float strength) {
		if (strength == 0 || layer.length() == 0 || !UCMClientConfig.HIT_FLASH.get()) return;
		for (Entity entity : who(layer.who(), anchor, source)) HitFlash.start(entity, layer.color(), strength, layer.length() * 20);
	}

	public static void camera(EffectFile.Camera layer, @Nullable Entity anchor, Vec3 at, @Nullable Entity source,
			float shake, float punch, float fov) {
		Entity player = Minecraft.getInstance().player;
		if (!who(layer.who(), anchor, source).contains(player)) return;
		HitFeedback.interrupted(0, shake);
		HitFeedback.zoom(fov, layer.length() * 20);
		Vec3 hit = source == null ? Vec3.ZERO : at.subtract(source.position()).multiply(1, 0, 1).normalize();
		if (hit == Vec3.ZERO) {
			HitFeedback.punch(-punch, 0, layer.length() * 20);
			return;
		}
		// along the view looks down, against it looks up
		float turn = (float) Mth.atan2(-hit.x, hit.z) - player.getYRot() * Mth.DEG_TO_RAD;
		HitFeedback.punch(punch * Mth.cos(turn), punch * Mth.sin(turn), layer.length() * 20);
	}

	// without a source, both is only the entity itself
	private static List<Entity> who(EffectFile.Who who, @Nullable Entity anchor, @Nullable Entity source) {
		Stream<Entity> about = switch (who) {
			case SELF -> Stream.of(anchor);
			case SOURCE -> Stream.of(source);
			case BOTH -> Stream.of(anchor, source);
		};
		return about.filter(Objects::nonNull).distinct().toList();
	}

	static double now() {
		Minecraft mc = Minecraft.getInstance();
		return mc.level.getGameTime() + (double) mc.getTimer().getGameTimeDeltaPartialTick(false);
	}

	private HitFeel() {
	}
}
