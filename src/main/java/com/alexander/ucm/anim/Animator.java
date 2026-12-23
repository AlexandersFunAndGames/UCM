package com.alexander.ucm.anim;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.Where;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Animator {
	private static final Map<LivingEntity, List<Track>> PLAYING = new HashMap<>();

	private static final class Track {
		private final Playing playing;
		private double reached = -1;
		private boolean dead;
		private final Map<Where, IntSet> struck = new HashMap<>();
		private long pass;
		private final Map<String, Object> given;
		private Map<String, Object> values = Map.of();
		@Nullable
		private AnimationValues declared;
		@Nullable
		private AnimationMovement.Start started;

		private Track(Playing playing, Map<String, Object> given) {
			this.playing = playing;
			this.given = given;
		}
	}

	public static void play(LivingEntity entity, Animation animation, float speed, int fadeIn, int fadeOut, @Nullable ResourceLocation firstPerson, boolean model,
		Map<String, Object> values) {
		PlatformHelper.getInstance().playAnimation(entity, add(entity, animation, speed, fadeIn, fadeOut, firstPerson, model, false, values));
	}

	public static void playToOthers(LivingEntity entity, Animation animation, int fadeIn, int fadeOut, @Nullable ResourceLocation firstPerson, boolean model) {
		PlatformHelper.getInstance().playAnimationToOthers(entity, add(entity, animation, 1, fadeIn, fadeOut, firstPerson, model, true, Map.of()));
	}

	private static Playing add(LivingEntity entity, Animation animation, float speed, int fadeIn, int fadeOut, @Nullable ResourceLocation firstPerson, boolean model, boolean move,
		Map<String, Object> values) {
		finish(entity, animation.id());
		List<Track> list = PLAYING.computeIfAbsent(entity, e -> new ArrayList<>());
		list.removeIf(track -> track.playing.animation().id().equals(animation.id()));
		Playing playing = new Playing(animation, entity.level().getGameTime(), speed, fadeIn, fadeOut, firstPerson, model, move);
		list.add(new Track(playing, values));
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
			if (playing.elapsed(now) > 0 && seconds(playing, now) >= animation.length()) advance(entity, track, now);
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
		for (LivingEntity entity : List.copyOf(PLAYING.keySet())) {
			if (entity.isRemoved()) {
				PLAYING.remove(entity);
				continue;
			}
			long now = entity.level().getGameTime();
			for (Track track : List.copyOf(tracks(entity))) {
				advance(entity, track, now);
				List<Track> list = PLAYING.get(entity);
				if (list != null && track.playing.done(now)) list.remove(track);
			}
			if (tracks(entity).isEmpty()) PLAYING.remove(entity);
		}
	}

	private static void advance(LivingEntity entity, Track track, long now) {
		Playing playing = track.playing;
		double from = track.reached;
		track.reached = seconds(playing, now);
		ResourceLocation id = playing.animation().id();
		AnimationValues declared = Scripts.current().animationValues().getOrDefault(id, AnimationValues.NONE);
		if (declared != track.declared) {
			track.values = declared.with(track.given);
			track.declared = declared;
		}
		List<AnimationEvent> events = Scripts.current().animationEvents().getOrDefault(id, List.of());
		List<AnimationHitbox> hitboxes = Scripts.current().animationHitboxes().getOrDefault(id, List.of());
		List<AnimationMovement> movements = entity instanceof Player ? List.of() : Scripts.current().animationMovements().getOrDefault(id, List.of());
		if (events.isEmpty() && hitboxes.isEmpty() && movements.isEmpty()) return;
		List<Pass> passes = Pass.between(playing.animation(), from, track.reached);
		for (AnimationEvent event : AnimationEvent.due(events, passes)) {
			if (over(entity, track)) return;
			event.run(entity, track.values, PlatformHelper.getInstance().stepBudget());
		}
		for (Pass pass : passes) {
			if (pass.index() != track.pass) track.struck.clear();
			track.pass = pass.index();
			for (AnimationHitbox hitbox : hitboxes) hit(entity, track, hitbox, hitbox.path(pass));
		}
		for (Pass pass : passes) {
			for (AnimationMovement movement : movements) {
				if (over(entity, track)) return;
				track.started = movement.move(entity, pass, track.started);
			}
		}
	}

	private static void hit(LivingEntity entity, Track track, AnimationHitbox hitbox, List<Move.Area> path) {
		if (path.isEmpty() || over(entity, track)) return;
		IntSet struck = track.struck.computeIfAbsent(hitbox.where(), where -> new IntOpenHashSet());
		int left = Hits.MAX_TARGETS;
		for (LivingEntity target : Hits.touching(entity, path)) {
			if (!target.isAlive() || struck.contains(target.getId()) || !hitbox.canHit(entity, target)) continue;
			struck.add(target.getId());
			hitbox.run(entity, target, track.values, PlatformHelper.getInstance().stepBudget());
			if (--left == 0 || over(entity, track)) return;
		}
	}

	private static boolean over(Entity entity, Track track) {
		return track.dead || !tracks(entity).contains(track);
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
