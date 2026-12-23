package com.alexander.ucm.anim;

import com.alexander.ucm.data.Scripts;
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
	private static final Map<Entity, List<Track>> PLAYING = new HashMap<>();

	private static final class Track {
		private final Playing playing;
		private double reached = -1;
		private boolean dead;

		private Track(Playing playing) {
			this.playing = playing;
		}
	}

	public static void play(LivingEntity entity, Animation animation, float speed, int fadeIn, int fadeOut, @Nullable ResourceLocation firstPerson, boolean model) {
		PlatformHelper.getInstance().playAnimation(entity, add(entity, animation, speed, fadeIn, fadeOut, firstPerson, model, false));
	}

	public static void playToOthers(LivingEntity entity, Animation animation, int fadeIn, int fadeOut, @Nullable ResourceLocation firstPerson, boolean model) {
		PlatformHelper.getInstance().playAnimationToOthers(entity, add(entity, animation, 1, fadeIn, fadeOut, firstPerson, model, true));
	}

	private static Playing add(LivingEntity entity, Animation animation, float speed, int fadeIn, int fadeOut, @Nullable ResourceLocation firstPerson, boolean model, boolean move) {
		finish(entity, animation.id());
		List<Track> list = PLAYING.computeIfAbsent(entity, e -> new ArrayList<>());
		list.removeIf(track -> track.playing.animation().id().equals(animation.id()));
		Playing playing = new Playing(animation, entity.level().getGameTime(), speed, fadeIn, fadeOut, firstPerson, model, move);
		list.add(new Track(playing));
		return playing;
	}

	public static void stop(LivingEntity entity, @Nullable ResourceLocation id, int fade) {
		if (remove(entity, id)) PlatformHelper.getInstance().stopAnimation(entity, id, fade);
	}

	public static void stopToOthers(LivingEntity entity, ResourceLocation id, int fade) {
		if (remove(entity, id)) PlatformHelper.getInstance().stopAnimationToOthers(entity, id, fade);
	}

	private static boolean remove(LivingEntity entity, @Nullable ResourceLocation id) {
		List<Track> old = List.copyOf(tracks(entity));
		finish(entity, id);
		List<Track> list = PLAYING.get(entity);
		if (list == null) return false;
		if (id != null) return list.removeIf(track -> old.contains(track) && track.playing.animation().id().equals(id));
		PLAYING.remove(entity);
		return true;
	}

	public static void finish(LivingEntity entity, @Nullable ResourceLocation id) {
		long now = entity.level().getGameTime();
		for (Track track : List.copyOf(tracks(entity))) {
			Playing playing = track.playing;
			Animation animation = playing.animation();
			if (id != null && !animation.id().equals(id) || animation.loop() == Animation.Loop.LOOP) continue;
			if (playing.elapsed(now) > 0 && seconds(playing, now) >= animation.length()) runEvents(entity, track, now);
		}
	}

	public static void died(LivingEntity entity) {
		tracks(entity).forEach(track -> track.dead = true);
	}

	public static List<Playing> active(Entity entity) {
		long now = entity.level().getGameTime();
		return tracks(entity).stream().map(track -> track.playing).filter(playing -> !playing.done(now)).toList();
	}

	private static List<Track> tracks(Entity entity) {
		return PLAYING.getOrDefault(entity, List.of());
	}

	public static void tick() {
		for (Entity entity : List.copyOf(PLAYING.keySet())) {
			if (entity.isRemoved()) {
				PLAYING.remove(entity);
				continue;
			}
			long now = entity.level().getGameTime();
			for (Track track : List.copyOf(tracks(entity))) {
				runEvents(entity, track, now);
				List<Track> list = PLAYING.get(entity);
				if (list != null && track.playing.done(now)) list.remove(track);
			}
			if (tracks(entity).isEmpty()) PLAYING.remove(entity);
		}
	}

	private static void runEvents(Entity entity, Track track, long now) {
		Playing playing = track.playing;
		double from = track.reached;
		track.reached = seconds(playing, now);
		List<AnimationEvent> events = Scripts.current().animationEvents().get(playing.animation().id());
		if (events == null) return;
		for (AnimationEvent event : AnimationEvent.due(events, playing.animation(), from, track.reached)) {
			if (track.dead || !tracks(entity).contains(track)) return;
			event.run(entity, PlatformHelper.getInstance().stepBudget());
		}
	}

	private static double seconds(Playing playing, long now) {
		return playing.elapsed(now) * (double) playing.speed() / 20 + 1e-4;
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
