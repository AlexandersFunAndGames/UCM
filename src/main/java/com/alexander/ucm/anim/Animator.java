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

	public static void play(LivingEntity entity, Animation animation, float speed, int fadeIn, int fadeOut, @Nullable ResourceLocation firstPerson, boolean model) {
		PlatformHelper.getInstance().playAnimation(entity, add(entity, animation, speed, fadeIn, fadeOut, firstPerson, model, false));
	}

	public static void playToOthers(LivingEntity entity, Animation animation, int fadeIn, int fadeOut, @Nullable ResourceLocation firstPerson, boolean model) {
		PlatformHelper.getInstance().playAnimationToOthers(entity, add(entity, animation, 1, fadeIn, fadeOut, firstPerson, model, true));
	}

	private static Playing add(LivingEntity entity, Animation animation, float speed, int fadeIn, int fadeOut, @Nullable ResourceLocation firstPerson, boolean model, boolean move) {
		List<Playing> list = PLAYING.computeIfAbsent(entity, e -> new ArrayList<>());
		list.removeIf(playing -> playing.animation().id().equals(animation.id()));
		Playing playing = new Playing(animation, entity.level().getGameTime(), speed, fadeIn, fadeOut, firstPerson, model, move);
		list.add(playing);
		return playing;
	}

	public static void stop(LivingEntity entity, @Nullable ResourceLocation id, int fade) {
		if (remove(entity, id)) PlatformHelper.getInstance().stopAnimation(entity, id, fade);
	}

	public static void stopToOthers(LivingEntity entity, ResourceLocation id, int fade) {
		if (remove(entity, id)) PlatformHelper.getInstance().stopAnimationToOthers(entity, id, fade);
	}

	private static boolean remove(LivingEntity entity, @Nullable ResourceLocation id) {
		List<Playing> list = PLAYING.get(entity);
		if (list == null) return false;
		if (id != null) return list.removeIf(playing -> playing.animation().id().equals(id));
		PLAYING.remove(entity);
		return true;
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
