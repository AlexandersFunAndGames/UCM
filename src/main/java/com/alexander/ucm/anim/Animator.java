package com.alexander.ucm.anim;

import com.alexander.ucm.attack.Attack;
import com.alexander.ucm.attack.PlayerAttacks;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Carry;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.PlayerMoves;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.Where;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

public final class Animator {
	private static final Map<LivingEntity, List<Track>> PLAYING = new HashMap<>();
	private static final Map<Player, List<Track>> ENDED = new HashMap<>();
	private static int plays = Integer.MIN_VALUE;
	public static final double JUST_BEFORE = 1e-6;

	private static final class Track {
		private Playing playing;
		@Nullable
		private final Attack attack;
		private double reached = -1;
		private long jumped = -1;
		private boolean dead;
		private final Map<Swing, IntSet> struck = new HashMap<>();
		private final RowCarry carry = new RowCarry();
		private final Map<String, Object> given;
		private Map<String, Object> values = Map.of();
		@Nullable
		private AnimationValues declared;
		@Nullable
		private AnimationMovement.Start started;
		private long ended = Long.MAX_VALUE;
		private long until;

		private Track(Playing playing, Map<String, Object> given, @Nullable Attack attack) {
			this.playing = playing;
			this.attack = attack;
			this.given = given;
		}

		private IntSet struck(AnimationHitbox hitbox, Pass pass) {
			return struck.computeIfAbsent(new Swing(hitbox.where(), pass.index()), swing -> new IntOpenHashSet());
		}
	}

	private record Swing(Where row, long pass) {
	}

	public static void play(LivingEntity entity, Animation animation, float speed, int fadeIn, int fadeOut, @Nullable ResourceLocation firstPerson, boolean model,
		Map<String, Object> values) {
		Playing playing = new Playing(animation, entity.level().getGameTime(), speed, fadeIn, fadeOut, firstPerson, model, false, plays++);
		add(entity, playing, values, null);
		PlatformHelper.getInstance().playAnimation(entity, playing);
	}

	public static void playToOthers(LivingEntity entity, Animation animation, int fadeIn, int fadeOut, @Nullable ResourceLocation firstPerson, boolean model, int sequence) {
		Playing playing = new Playing(animation, entity.level().getGameTime(), 1, fadeIn, fadeOut, firstPerson, model, true, sequence);
		add(entity, playing, Map.of(), null);
		PlatformHelper.getInstance().playAnimationToOthers(entity, playing);
	}

	public static void playToOthers(Player player, Playing playing, Map<String, Object> values, Attack attack) {
		add(player, playing, values, attack);
		PlatformHelper.getInstance().playAnimationToOthers(player, playing);
	}

	private static void add(LivingEntity entity, Playing playing, Map<String, Object> values, @Nullable Attack attack) {
		ResourceLocation id = playing.animation().id();
		finish(entity, id);
		dropEnded(entity, id);
		List<Track> list = PLAYING.computeIfAbsent(entity, e -> new ArrayList<>());
		list.removeIf(track -> track.playing.animation().id().equals(id));
		list.add(new Track(playing, values, attack));
	}

	public static void stop(LivingEntity entity, @Nullable ResourceLocation id, int fade) {
		if (remove(entity, id)) PlatformHelper.getInstance().stopAnimation(entity, id, fade);
	}

	public static void stopToOthers(LivingEntity entity, ResourceLocation id, int fade) {
		if (remove(entity, id)) PlatformHelper.getInstance().stopAnimationToOthers(entity, id, fade);
	}

	public static void endToOthers(Player player, ResourceLocation id, int fade) {
		if (end(player, id)) PlatformHelper.getInstance().stopAnimationToOthers(player, id, fade);
	}

	public static boolean end(Player player, ResourceLocation id) {
		tracks(player).stream().filter(track -> track.playing.animation().id().equals(id)).findFirst().ifPresent(track -> keep(player, track));
		return removeRunning(player, id);
	}

	private static void keep(Player player, Track track) {
		if (track.dead || !Scripts.current().animationHitboxes().containsKey(track.playing.animation().id())) return;
		track.ended = player.level().getGameTime();
		track.until = track.ended + PlayerMoves.lateSlack(player, track.playing);
		ENDED.computeIfAbsent(player, p -> new ArrayList<>()).add(track);
	}

	public static void dropEnded(LivingEntity entity, @Nullable ResourceLocation id) {
		if (ENDED.containsKey(entity)) ENDED.get(entity).removeIf(track -> id == null || track.playing.animation().id().equals(id));
	}

	public static void dropEndedMove(Player player) {
		if (ENDED.containsKey(player)) ENDED.get(player).removeIf(track -> track.playing.move());
	}

	private static void dropOld(Player player, List<Track> ended) {
		long now = player.level().getGameTime();
		ended.removeIf(track -> now > track.until || (track.attack != null ? !track.attack.fits(player) : track.playing.move() && !PlayerMoves.sameWeapon(player)));
	}

	private static boolean remove(LivingEntity entity, @Nullable ResourceLocation id) {
		dropEnded(entity, id);
		return removeRunning(entity, id);
	}

	private static boolean removeRunning(LivingEntity entity, @Nullable ResourceLocation id) {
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
		ENDED.remove(entity);
	}

	public static List<Playing> active(Entity entity) {
		long now = entity.level().getGameTime();
		return tracks(entity).stream().map(track -> track.playing).filter(playing -> !playing.done(now)).toList();
	}

	public static boolean has(Player player, Playing playing) {
		for (Track track : tracks(player)) {
			if (track.playing == playing) return true;
		}
		return false;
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
				if (list != null && track.playing.done(now) && list.remove(track) && entity instanceof Player player) keep(player, track);
			}
			if (tracks(entity).isEmpty()) PLAYING.remove(entity);
		}
		ENDED.forEach(Animator::dropOld);
		ENDED.values().removeIf(List::isEmpty);
	}

	private static void advance(LivingEntity entity, Track track, long now) {
		if (!(entity instanceof Player)) skip(entity, track, now);
		run(entity, track, seconds(track.playing, now), List.of());
	}

	private static void run(LivingEntity entity, Track track, double to, List<Pass> next) {
		double from = track.reached;
		track.reached = to;
		Animation animation = track.playing.animation();
		ResourceLocation id = animation.id();
		List<AnimationEvent> events = Scripts.current().animationEvents().getOrDefault(id, List.of());
		List<AnimationTicks> ticks = Scripts.current().animationTicks().getOrDefault(id, List.of());
		List<AnimationHitbox> hitboxes = Scripts.current().animationHitboxes().getOrDefault(id, List.of());
		List<AnimationMovement> movements = Scripts.current().animationMovements().getOrDefault(id, List.of());
		if (events.isEmpty() && ticks.isEmpty() && hitboxes.isEmpty() && movements.isEmpty()) return;
		Map<String, Object> values = values(track);
		List<Pass> passes = Pass.between(animation, from, to);
		for (AnimationEvent event : AnimationEvent.due(events, passes)) {
			if (over(entity, track)) return;
			event.run(entity, values, PlatformHelper.getInstance().stepBudget());
		}
		for (AnimationTicks row : ticks) {
			if (!row.due(passes) || row.due(next)) continue;
			if (over(entity, track)) return;
			row.run(entity, values, PlatformHelper.getInstance().stepBudget());
		}
		long oldest = (entity instanceof Player player ? reportable(player, track) : passes).getFirst().index();
		track.struck.keySet().removeIf(swing -> swing.pass < oldest);
		for (Pass pass : passes) {
			for (AnimationHitbox hitbox : hitboxes) {
				if (!hitbox.row().leaves(pass)) continue;
				if (over(entity, track)) return;
				if (entity instanceof Player player) ThrownRow.start(player, track.playing, hitbox.row(), pass.index(), track.given);
				else hitbox.fail("only players throw their weapon, use another shape for " + EntityType.getKey(entity.getType()));
			}
		}
		if (!(entity instanceof Player)) {
			for (Pass pass : passes) {
				for (AnimationHitbox hitbox : hitboxes) mobHits(entity, track, hitbox, pass);
			}
			for (Pass pass : passes) {
				for (AnimationMovement movement : movements) {
					if (over(entity, track)) return;
					track.started = movement.move(entity, pass, track.started);
				}
			}
		}
		if (over(entity, track)) return;
		List<AnimationCarry> carries = Scripts.current().animationCarries().getOrDefault(id, List.of());
		for (Pass pass : passes) track.carry.tick(entity, carries, pass);
	}

	private static void skip(LivingEntity mob, Track track, long now) {
		Animation animation = track.playing.animation();
		List<AnimationSkip> rows = Scripts.current().animationSkips().getOrDefault(animation.id(), List.of());
		if (rows.isEmpty() || track.dead || !mob.onGround() && !mob.isInLiquid()) return;
		double at = seconds(track.playing, now);
		Pass pass = Pass.between(animation, at, at).getFirst();
		for (AnimationSkip row : rows) {
			if (!row.holds(pass)) continue;
			jump(mob, track, now, row, pass);
			return;
		}
	}

	private static void jump(LivingEntity entity, Track track, long now, AnimationSkip row, Pass pass) {
		Playing before = track.playing;
		double start = row.before(before.animation(), pass), seconds = row.target(before.animation(), pass), reached = seconds - JUST_BEFORE;
		Playing jumped = before.jump(now, seconds);
		if (track.reached < start) {
			run(entity, track, start, Pass.between(before.animation(), reached, seconds(jumped, now)));
			if (over(entity, track)) return;
		}
		track.jumped = now;
		track.playing = jumped;
		track.reached = reached;
		if (entity instanceof Player player) PlayerAttacks.jumped(player, before, jumped);
		PlatformHelper.getInstance().jumpAnimationToOthers(entity, jumped, seconds);
	}

	private static Map<String, Object> values(Track track) {
		AnimationValues declared = Scripts.current().animationValues().getOrDefault(track.playing.animation().id(), AnimationValues.NONE);
		if (declared != track.declared) {
			track.values = declared.with(track.given);
			track.declared = declared;
		}
		return track.values;
	}

	private static void mobHits(LivingEntity entity, Track track, AnimationHitbox hitbox, Pass pass) {
		HitboxRow row = hitbox.row();
		if (!row.out(pass) || over(entity, track)) return;
		IntSet struck = track.struck(hitbox, pass);
		if (row.blade()) {
			if (struck.add(entity.getId())) hitbox.fail("only players have a blade, use another shape for " + EntityType.getKey(entity.getType()));
			return;
		}
		int left = Hits.MAX_TARGETS;
		for (LivingEntity target : Hits.touching(entity, row.path(pass))) {
			if (!target.isAlive() || struck.contains(target.getId()) || !row.canHit(entity, target)) continue;
			struck.add(target.getId());
			take(entity, track, target, pass);
			hitbox.run(entity, target, struck.size() == 1, null, track.values, PlatformHelper.getInstance().stepBudget());
			if (--left == 0 || over(entity, track)) return;
		}
	}

	private static void take(LivingEntity entity, Track track, LivingEntity target, Pass pass) {
		if (track.ended != Long.MAX_VALUE || !Carry.canCarry(target)) return;
		List<AnimationCarry> rows = Scripts.current().animationCarries().getOrDefault(track.playing.animation().id(), List.of());
		if (track.carry.add(entity, target, rows, pass) && entity instanceof ServerPlayer player) PlatformHelper.getInstance().carry(player, track.playing.number(), target.getId());
	}

	static void take(Player player, ResourceLocation id, int number, long index, LivingEntity target) {
		for (Track track : tracks(player)) {
			if (track.playing.number() != number || !track.playing.animation().id().equals(id)) continue;
			double at = seconds(track.playing, player.level().getGameTime());
			Pass pass = Pass.between(track.playing.animation(), at, at).getFirst();
			if (pass.index() == index) take(player, track, target, pass);
			return;
		}
	}

	@Nullable
	static AnimationHitbox hitbox(ResourceLocation id, int index) {
		return Scripts.current().animationHitboxes().getOrDefault(id, List.of()).stream().filter(hitbox -> hitbox.row().index() == index).findFirst().orElse(null);
	}

	public static void hit(Player player, ResourceLocation id, int number, int index, List<Integer> targets) {
		if (!player.isAlive() || player.isSpectator()) return;
		if (ENDED.containsKey(player)) dropOld(player, ENDED.get(player));
		List<Track> ended = ENDED.getOrDefault(player, List.of());
		Track track = Stream.concat(tracks(player).stream(), ended.stream()).filter(t -> t.playing.number() == number && t.playing.animation().id().equals(id)).findFirst().orElse(null);
		AnimationHitbox hitbox = hitbox(id, index);
		if (track == null || hitbox == null) return;
		List<Pass> passes = reportable(player, track).stream().filter(hitbox.row()::out).toList();
		for (int target : targets.stream().distinct().toList()) {
			for (Pass pass : passes) {
				if (over(player, track)) return;
				if (hitReported(player, track, hitbox, pass, target)) break;
			}
		}
	}

	public static void skipRow(Player player, ResourceLocation id, int number, int index) {
		if (!player.isAlive()) return;
		Track track = tracks(player).stream().filter(t -> t.playing.number() == number && t.playing.animation().id().equals(id)).findFirst().orElse(null);
		AnimationSkip row = Scripts.current().animationSkips().getOrDefault(id, List.of()).stream().filter(r -> r.index() == index).findFirst().orElse(null);
		if (track == null || row == null || !PlayerMoves.grounded(player)) return;
		long now = player.level().getGameTime();
		if (track.jumped == now) return;
		for (Pass pass : reportable(player, track)) {
			if (!row.holds(pass) || row.target(track.playing.animation(), pass) <= seconds(track.playing, now)) continue;
			jump(player, track, now, row, pass);
			return;
		}
	}

	private static boolean hitReported(Player player, Track track, AnimationHitbox hitbox, Pass pass, int id) {
		HitboxRow row = hitbox.row();
		IntSet struck = track.struck(hitbox, pass);
		if (struck.contains(id) || !(player.level().getEntity(id) instanceof LivingEntity target)) return false;
		if (!row.canTarget(player, target)) return false;
		List<Move.Area> path = row.blade() ? Hits.around(player, Scripts.current().moves().weapon(player), row.hit()) : row.path(pass);
		if (!PlayerMoves.touched(player, row.hit(), path, target, row.throughWalls())) return false;
		struck.add(id);
		take(player, track, target, pass);
		hitbox.run(player, target, struck.size() == 1, null, values(track), PlatformHelper.getInstance().stepBudget());
		return true;
	}

	private static List<Pass> reportable(Player player, Track track) {
		Playing playing = track.playing;
		long now = player.level().getGameTime();
		long latest = Math.min(now + 1, track.ended) + PlayerMoves.slack(player);
		return Pass.between(playing.animation(), seconds(playing, now - PlayerMoves.lateSlack(player, playing)), seconds(playing, latest));
	}

	private static boolean over(Entity entity, Track track) {
		return track.dead || !tracks(entity).contains(track) && !ENDED.getOrDefault(entity, List.of()).contains(track);
	}

	public static double seconds(Playing playing, long now) {
		return playing.elapsed(now) * (double) playing.speed() / 20 + 1e-4;
	}

	public static void forget(Entity entity) {
		PLAYING.remove(entity);
		ENDED.remove(entity);
		ThrownRow.forget(entity);
	}

	public static void clear() {
		PLAYING.clear();
		ENDED.clear();
		ThrownRow.clear();
	}

	private Animator() {
	}
}
