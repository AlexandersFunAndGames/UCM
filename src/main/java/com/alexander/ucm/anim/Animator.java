package com.alexander.ucm.anim;

import com.alexander.ucm.platform.PlatformHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Animator {
	private static final Map<Entity, List<Playing>> PLAYING = new HashMap<>();

	public static void play(LivingEntity entity, Animation animation, float speed, int fadeIn, int fadeOut) {
		List<Playing> list = PLAYING.computeIfAbsent(entity, e -> new ArrayList<>());
		list.removeIf(playing -> playing.animation().id().equals(animation.id()));
		Playing playing = new Playing(animation, entity.level().getGameTime(), speed, fadeIn, fadeOut);
		list.add(playing);
		PlatformHelper.getInstance().playAnimation(entity, playing);
	}

	public static void stop(LivingEntity entity, @Nullable ResourceLocation id, int fade) {
		List<Playing> list = PLAYING.get(entity);
		if (list == null) return;
		if (id == null) PLAYING.remove(entity);
		else if (!list.removeIf(playing -> playing.animation().id().equals(id))) return;
		PlatformHelper.getInstance().stopAnimation(entity, id, fade);
	}

	public static List<Playing> active(Entity entity) {
		List<Playing> list = PLAYING.get(entity);
		if (list == null) return List.of();
		long now = entity.level().getGameTime();
		list.removeIf(playing -> playing.done(now));
		if (list.isEmpty()) PLAYING.remove(entity);
		return list;
	}

	public static void forget(Entity entity) {
		PLAYING.remove(entity);
	}

	public static void clear() {
		PLAYING.clear();
	}

	private Animator() {
	}
}
