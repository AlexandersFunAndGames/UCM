package com.alexander.ucm.anim;

import com.alexander.ucm.attack.Attack;
import com.alexander.ucm.attack.AttackBlockers;
import com.alexander.ucm.attack.PlayerAttacks;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Carry;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Strike;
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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

public final class Animator {
	private static final Map<LivingEntity, List<Track>> PLAYING = new HashMap<>();
	// players' last reports can arrive after a track ends
	private static final Map<Player, List<Track>> ENDED = new HashMap<>();
	// stopped on the server already, only for players who come near during the fade
	private static final Map<LivingEntity, List<Playing>> FADING = new HashMap<>();
	// starts low, attack animations are numbered by attack sequence (around 0)
	private static int plays = Integer.MIN_VALUE;
	public static final double JUST_BEFORE = 1e-6;

	private static final class Track {
		private Playing playing;
		@Nullable
		private final Attack attack;
		// below 0 so rows at 0 run on the first tick
		private double reached = -1;
		private long jumped = -1;
		// rows that jumped in that tick
		private final IntSet jumps = new IntOpenHashSet();
		// skips the client asked for, it counts them too
		private int asked;
		private long hitAt = -1;
		private boolean thrownHit;
		// its own tick clears horizontalCollision before we look at it
		private boolean walled;
		// what the client still plays until it hears of a jump
		@Nullable
		private Playing before;
		private boolean dead;
		private final Map<Swing, IntSet> struck = new HashMap<>();
		private final RowCarry carry = new RowCarry();
		// kept apart so a reload can change defaults under a loop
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

	// row is a place in the file, a reload makes new hitbox objects
	private record Swing(Where row, long pass) {
	}

	public static void play(LivingEntity entity, Animation animation, float speed, int fadeIn, int fadeOut, double duration, @Nullable ResourceLocation firstPerson,
		boolean model, Map<String, Object> values) {
		Playing playing = workOut(entity, new Playing(animation, entity.level().getGameTime(),
			speed, fadeIn, fadeOut, firstPerson, model, false, true, plays++).lasting(duration), values);
		add(entity, playing, values, null);
		QuerySync.play(entity, playing);
		// a query can have stopped it
		if (has(entity, playing)) PlatformHelper.getInstance().playAnimation(entity, playing);
	}

	public static Playing workOut(LivingEntity entity, Playing playing, Map<String, Object> given) {
		AnimationValues declared = declared(playing.animation());
		PlayRows.Script script = Scripts.current().playRows().get(playing.animation().id());
		if (script == null && declared.defaults().isEmpty()) return playing;
		Map<String, Object> values = declared.with(given);
		return playing.with(script == null ? null : script.play(entity, entity.level(), values, PlatformHelper.getInstance().stepBudget()),
			AnimationValues.numbers(values));
	}

	public static void playToOthers(Player player, Playing playing, Map<String, Object> values, Attack attack) {
		add(player, playing, values, attack);
		QuerySync.play(player, playing);
		if (has(player, playing)) PlatformHelper.getInstance().playAnimationToOthers(player, playing);
	}

	private static void add(LivingEntity entity, Playing playing, Map<String, Object> values, @Nullable Attack attack) {
		ResourceLocation id = playing.animation().id();
		finish(entity, id);
		dropEnded(entity, id);
		List<Track> list = PLAYING.computeIfAbsent(entity, e -> new ArrayList<>());
		list.removeIf(track -> track.playing.animation().id().equals(id));
		list.add(new Track(playing, values, attack));
	}

	public static void stopWorkedOut() {
		for (LivingEntity entity : List.copyOf(PLAYING.keySet())) {
			for (Track track : List.copyOf(tracks(entity))) {
				if (workedOut(track)) stop(entity, track.playing.animation().id(), PlayerAttacks.FADE);
			}
		}
		ENDED.values().forEach(ended -> ended.removeIf(Animator::workedOut));
	}

	private static boolean workedOut(Track track) {
		return track.playing.rows() != null || Scripts.current().playRows().containsKey(track.playing.animation().id());
	}

	public static void stop(LivingEntity entity, @Nullable ResourceLocation id, int fade) {
		if (remove(entity, id, fade)) PlatformHelper.getInstance().stopAnimation(entity, id, fade);
	}

	public static void stopToOthers(LivingEntity entity, ResourceLocation id, int fade) {
		if (remove(entity, id, fade)) PlatformHelper.getInstance().stopAnimationToOthers(entity, id, fade);
	}

	public static void endToOthers(Player player, ResourceLocation id, int fade) {
		keep(player, id);
		if (removeRunning(player, id, fade)) PlatformHelper.getInstance().stopAnimationToOthers(player, id, fade);
	}

	public static void end(Player player, Playing playing) {
		ResourceLocation id = playing.animation().id();
		keep(player, id);
		removeRunning(player, id, playing.fadeOut());
	}

	// call before the last events run, they can stop or replay it
	private static void keep(Player player, ResourceLocation id) {
		tracks(player).stream().filter(track -> track.playing.animation().id().equals(id)).findFirst().ifPresent(track -> keep(player, track));
	}

	private static void keep(Player player, Track track) {
		if (track.dead || !Scripts.current().animationHitboxes().containsKey(track.playing.animation().id())) return;
		track.ended = player.level().getGameTime();
		track.until = track.ended + PlayerAttacks.lateSlack(player, track.playing);
		ENDED.computeIfAbsent(player, p -> new ArrayList<>()).add(track);
	}

	public static void dropEnded(LivingEntity entity, @Nullable ResourceLocation id) {
		if (ENDED.containsKey(entity)) ENDED.get(entity).removeIf(track -> id == null || track.playing.animation().id().equals(id));
	}

	public static void dropEndedAttack(Player player) {
		if (ENDED.containsKey(player)) ENDED.get(player).removeIf(track -> track.playing.move());
	}

	private static void dropOld(Player player, List<Track> ended) {
		long now = player.level().getGameTime();
		ended.removeIf(track -> now > track.until || track.attack != null && !track.attack.fits(player));
	}

	private static boolean remove(LivingEntity entity, @Nullable ResourceLocation id, int fade) {
		dropEnded(entity, id);
		return removeRunning(entity, id, fade);
	}

	private static boolean removeRunning(LivingEntity entity, @Nullable ResourceLocation id, int fade) {
		// the last event can replay this animation, that new track stays
		List<Track> old = List.copyOf(tracks(entity));
		finish(entity, id);
		List<Track> list = PLAYING.get(entity);
		if (list == null) return false;
		List<Track> stopped = list.stream().filter(track -> id == null || old.contains(track) && track.playing.animation().id().equals(id)).toList();
		list.removeAll(stopped);
		if (list.isEmpty()) PLAYING.remove(entity);
		long now = entity.level().getGameTime();
		List<Playing> fading = FADING.computeIfAbsent(entity, e -> new ArrayList<>());
		for (Track track : stopped) fading.add(track.playing.over(now) ? track.playing : track.playing.stop(now, fade));
		return id == null || !stopped.isEmpty();
	}

	// goals and attacks end animations before our tick
	public static void finish(LivingEntity entity, @Nullable ResourceLocation id) {
		long now = entity.level().getGameTime();
		for (Track track : List.copyOf(tracks(entity))) {
			Playing playing = track.playing;
			Animation animation = playing.animation();
			if (id != null && !animation.id().equals(id)) continue;
			boolean ranOut = now >= playing.ends() || animation.loop() != Animation.Loop.LOOP && seconds(playing, now) >= animation.length();
			// not on tick 0, a 0 second self playing animation recurses forever
			if (playing.elapsed(now) > 0 && ranOut) advance(entity, track, now);
		}
	}

	// call before death scripts, animations they play still run events
	public static void died(LivingEntity entity) {
		tracks(entity).forEach(track -> track.dead = true);
		ENDED.remove(entity);
	}

	public static List<Playing> active(Entity entity) {
		long now = entity.level().getGameTime();
		return tracks(entity).stream().map(track -> track.playing).filter(playing -> !playing.done(now)).toList();
	}

	public static boolean playing(LivingEntity entity, @Nullable ResourceLocation id) {
		long now = entity.level().getGameTime();
		for (Track track : tracks(entity)) {
			if (!track.playing.over(now) && (id == null || track.playing.animation().id().equals(id))) return true;
		}
		return false;
	}

	// null once it's gone, and for a value that is text
	@Nullable
	public static Float value(LivingEntity entity, ResourceLocation id, String name) {
		// the newest is last, older ones can still be fading out
		return visible(entity).stream().filter(playing -> playing.animation().id().equals(id)).reduce((older, newer) -> newer)
			.map(playing -> playing.values(entity.level().getGameTime()).get(name)).orElse(null);
	}

	public static List<Playing> visible(Entity entity) {
		long now = entity.level().getGameTime();
		return Stream.concat(FADING.getOrDefault(entity, List.of()).stream().filter(playing -> !playing.done(now)), active(entity).stream()).toList();
	}

	public static boolean has(LivingEntity entity, Playing playing) {
		for (Track track : tracks(entity)) {
			if (track.playing == playing) return true;
		}
		return false;
	}

	private static List<Track> tracks(Entity entity) {
		return PLAYING.getOrDefault(entity, List.of());
	}

	public static void tick() {
		// copies, events can play and stop animations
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
			else if (!Scripts.current().animationQueries().isEmpty()) sendQueries(entity);
		}
		FADING.entrySet().removeIf(entry -> {
			long now = entry.getKey().level().getGameTime();
			entry.getValue().removeIf(playing -> playing.done(now));
			return entry.getValue().isEmpty();
		});
		ENDED.forEach(Animator::dropOld);
		ENDED.values().removeIf(List::isEmpty);
	}

	private static void sendQueries(LivingEntity entity) {
		Set<CustomQuery> read = new HashSet<>();
		for (Track track : tracks(entity)) QuerySync.read(track.playing, read);
		QuerySync.send(entity, read);
	}

	private static void advance(LivingEntity entity, Track track, long now) {
		// still fading out, but its rows are over
		if (track.reached >= track.playing.endSeconds()) return;
		skip(entity, track, now);
		run(entity, track, seconds(track.playing, now), List.of());
	}

	private static void run(LivingEntity entity, Track track, double to, List<Pass> next) {
		double from = track.reached;
		// set first, an end event can play its own animation again
		track.reached = to;
		Animation animation = track.playing.animation();
		ResourceLocation id = animation.id();
		List<AnimationEvent> events = Scripts.current().animationEvents().getOrDefault(id, List.of());
		List<AnimationTicks> ticks = Scripts.current().animationTicks().getOrDefault(id, List.of());
		List<AnimationHitbox> hitboxes = Scripts.current().animationHitboxes().getOrDefault(id, List.of());
		PlayRows own = track.playing.rows();
		List<AnimationMovement> movements = own == null ? Scripts.current().animationMovements().getOrDefault(id, List.of()) : own.movements();
		if (events.isEmpty() && ticks.isEmpty() && hitboxes.isEmpty() && movements.isEmpty()) return;
		Map<String, Object> values = values(track, entity.level().getGameTime());
		List<Pass> passes = track.playing.passes(from, to);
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
				HitboxRow row = track.playing.row(hitbox);
				if (!row.leaves(pass)) continue;
				if (over(entity, track)) return;
				if (entity instanceof Player player) ThrownRow.start(player, track.playing, row, pass.index(), track.given);
				else hitbox.fail("only players throw their weapon, use another shape for " + EntityType.getKey(entity.getType()));
			}
		}
		// players report their own hits and move themselves
		if (!(entity instanceof Player)) {
			for (Pass pass : passes) {
				for (AnimationHitbox hitbox : hitboxes) mobHits(entity, track, hitbox, pass);
			}
			track.walled = false;
			for (Pass pass : passes) {
				for (AnimationMovement movement : movements) {
					if (over(entity, track)) return;
					track.started = movement.move(entity, pass, track.started);
					track.walled |= entity.horizontalCollision;
				}
			}
		}
		if (over(entity, track)) return;
		List<AnimationCarry> carries = Scripts.current().animationCarries().getOrDefault(id, List.of());
		for (Pass pass : passes) track.carry.tick(entity, carries, pass);
	}

	// players ask for their skips, except the ones only we know about
	private static void skip(LivingEntity entity, Track track, long now) {
		Animation animation = track.playing.animation();
		List<AnimationSkip> rows = Scripts.current().animationSkips().getOrDefault(animation.id(), List.of());
		if (rows.isEmpty() || track.dead || track.jumped == now || now >= track.playing.ends()) return;
		double at = seconds(track.playing, now);
		Pass pass = Pass.between(animation, at, at).getFirst();
		for (AnimationSkip row : rows) {
			if (!row.holds(pass) || !due(entity, track, row, pass)) continue;
			// a condition can call a function that stops it
			if (!over(entity, track)) jump(entity, track, now, row, pass, true);
			return;
		}
	}

	private static boolean due(LivingEntity entity, Track track, AnimationSkip row, Pass pass) {
		boolean player = entity instanceof Player;
		return switch (row.when()) {
			case LAND -> !player && (entity.onGround() || entity.isInLiquid());
			case WALL -> !player && (entity.horizontalCollision || track.walled);
			case HIT -> (!player || track.thrownHit) && hit(track, row, pass, 0, 0);
			case RELEASE -> false;
			case BLOCK -> Scripts.current().skipConditions().getOrDefault(track.playing.animation().id(), List.of()).stream()
				.anyMatch(condition -> condition.row() == row.index()
					&& condition.holds(entity, values(track, entity.level().getGameTime()), PlatformHelper.getInstance().stepBudget()));
		};
	}

	private static boolean hit(Track track, AnimationSkip row, Pass at, int early, int late) {
		if (track.hitAt < 0) return false;
		return track.playing.passes(seconds(track.playing, track.hitAt - early), seconds(track.playing, track.hitAt + late)).stream()
			.anyMatch(pass -> pass.index() == at.index() && row.holds(pass));
	}

	private static void jump(LivingEntity entity, Track track, long now, AnimationSkip row, Pass pass, boolean tell) {
		Playing before = track.playing;
		double start = row.before(before.animation(), pass), seconds = row.target(before.animation(), pass), reached = seconds - JUST_BEFORE;
		Playing jumped = before.jump(now, seconds).told(tell);
		if (track.reached < start) {
			run(entity, track, start, Pass.between(before.animation(), reached, seconds(jumped, now)));
			if (over(entity, track)) return;
		}
		if (track.jumped != now) track.jumps.clear();
		track.jumps.add(row.index());
		track.jumped = now;
		track.playing = jumped;
		track.reached = reached;
		track.before = tell ? before : null;
		track.hitAt = -1;
		track.thrownHit = false;
		if (entity instanceof Player player) PlayerAttacks.jumped(player, before, jumped);
		if (tell) PlatformHelper.getInstance().jumpAnimation(entity, jumped, seconds, track.asked);
		else PlatformHelper.getInstance().jumpAnimationToOthers(entity, jumped, seconds);
	}

	private static Map<String, Object> values(Track track, long now) {
		AnimationValues declared = declared(track.playing.animation());
		if (track.playing.number() == Playing.CHARGING) return declared.with(Map.of("held", (double) track.playing.values(now).getOrDefault("held", 0F)));
		if (declared != track.declared) {
			track.values = declared.with(track.given);
			track.declared = declared;
		}
		return track.values;
	}

	private static AnimationValues declared(Animation animation) {
		return Scripts.current().animationValues().getOrDefault(animation.id(), AnimationValues.NONE);
	}

	private static void mobHits(LivingEntity entity, Track track, AnimationHitbox hitbox, Pass pass) {
		HitboxRow row = track.playing.row(hitbox);
		if (!row.out(pass) || over(entity, track)) return;
		IntSet struck = track.struck(hitbox, pass);
		if (row.blade()) {
			if (struck.add(entity.getId())) hitbox.fail("only players have a blade, use another shape for " + EntityType.getKey(entity.getType()));
			return;
		}
		int left = Hits.MAX_TARGETS;
		for (LivingEntity target : Hits.touching(entity, row.path(pass))) {
			// an earlier target's actions can kill this one
			if (!target.isAlive() || struck.contains(target.getId()) || !row.canHit(entity, target)) continue;
			struck.add(target.getId());
			track.hitAt = entity.level().getGameTime();
			take(entity, track, target, pass);
			hitbox.run(entity, target, struck.size() == 1, null, Strike.NONE, track.values, PlatformHelper.getInstance().stepBudget());
			if (--left == 0 || over(entity, track)) return;
		}
	}

	private static void take(LivingEntity entity, Track track, LivingEntity target, Pass pass) {
		if (track.ended != Long.MAX_VALUE || !Carry.canCarry(target)) return;
		List<AnimationCarry> rows = Scripts.current().animationCarries().getOrDefault(track.playing.animation().id(), List.of());
		if (track.carry.add(entity, target, rows, pass) && entity instanceof ServerPlayer player)
			PlatformHelper.getInstance().carry(player, track.playing.number(), target.getId());
	}

	static void thrownHit(Player player, ResourceLocation id, int number, long index, LivingEntity target) {
		for (Track track : tracks(player)) {
			if (track.playing.number() != number || !track.playing.animation().id().equals(id)) continue;
			double at = seconds(track.playing, player.level().getGameTime());
			Pass pass = Pass.between(track.playing.animation(), at, at).getFirst();
			if (pass.index() != index) return;
			track.hitAt = player.level().getGameTime();
			track.thrownHit = true;
			take(player, track, target, pass);
			return;
		}
	}

	@Nullable
	static AnimationHitbox hitbox(ResourceLocation id, int index) {
		return Scripts.current().animationHitboxes().getOrDefault(id, List.of()).stream()
			.filter(hitbox -> hitbox.row().index() == index).findFirst().orElse(null);
	}

	public static void hit(Player player, ResourceLocation id, int number, int index, List<Integer> targets, Strike strike) {
		if (!player.isAlive() || player.isSpectator() || !AttackBlockers.allows(player)) return;
		if (ENDED.containsKey(player)) dropOld(player, ENDED.get(player));
		List<Track> ended = ENDED.getOrDefault(player, List.of());
		Track track = Stream.concat(tracks(player).stream(), ended.stream())
			.filter(t -> t.playing.number() == number && t.playing.animation().id().equals(id))
			.findFirst().orElse(null);
		AnimationHitbox hitbox = hitbox(id, index);
		if (track == null || hitbox == null) return;
		List<Pass> known = reportable(player, track);
		List<Pass> passes = Stream.concat(known.stream(), beforeJump(player, track).stream()).filter(track.playing.row(hitbox)::out).toList();
		for (int target : targets.stream().distinct().toList()) {
			for (Pass pass : passes) {
				if (over(player, track)) return;
				if (!hitReported(player, track, hitbox, pass, target, strike)) continue;
				if (known.contains(pass)) {
					track.hitAt = player.level().getGameTime();
					track.thrownHit = false;
				}
				break;
			}
		}
	}

	public static void skipRow(Player player, ResourceLocation id, int number, int index) {
		if (!player.isAlive()) return;
		Track track = tracks(player).stream().filter(t -> t.playing.number() == number && t.playing.animation().id().equals(id)).findFirst().orElse(null);
		AnimationSkip row = Scripts.current().animationSkips().getOrDefault(id, List.of()).stream().filter(r -> r.index() == index).findFirst().orElse(null);
		if (track == null) return;
		track.asked++;
		if (row == null || !skipRow(player, track, row)) refuse(player, track);
	}

	private static boolean skipRow(Player player, Track track, AnimationSkip row) {
		long now = player.level().getGameTime();
		// once per row and tick, loop passes can be close enough right away
		if (track.jumped == now && track.jumps.contains(row.index())) return false;
		for (Pass pass : reportable(player, track)) {
			// skip passed ones, jumping back would run what's after twice
			if (!row.holds(pass) || row.target(track.playing.animation(), pass) <= seconds(track.playing, now) || !allowed(player, track, row, pass)) continue;
			jump(player, track, now, row, pass, false);
			return true;
		}
		return false;
	}

	// it skipped already, so it has to go back to where we are
	private static void refuse(Player player, Track track) {
		Playing before = track.playing;
		track.playing = before.told(true);
		PlayerAttacks.jumped(player, before, track.playing);
		double seconds = before.elapsed(player.level().getGameTime()) * (double) before.speed() / 20;
		if (player instanceof ServerPlayer asking) PlatformHelper.getInstance().refuseSkip(asking, track.playing, seconds, track.asked);
	}

	private static boolean allowed(Player player, Track track, AnimationSkip row, Pass pass) {
		return switch (row.when()) {
			case LAND -> PlayerAttacks.grounded(player);
			case WALL -> PlayerAttacks.walled(player);
			case HIT -> hit(track, row, pass, PlayerAttacks.lateSlack(player, track.playing), PlayerAttacks.slack(player));
			case RELEASE -> true;
			case BLOCK -> false;
		};
	}

	private static boolean hitReported(Player player, Track track, AnimationHitbox hitbox, Pass pass, int id, Strike strike) {
		HitboxRow row = track.playing.row(hitbox);
		IntSet struck = track.struck(hitbox, pass);
		if (struck.contains(id) || !(player.level().getEntity(id) instanceof LivingEntity target)) return false;
		if (!row.canTarget(player, target)) return false;
		List<Move.Area> path = row.blade() ? Hits.around(player, Scripts.current().moves().weapon(player), row.hit()) : row.path(pass);
		if (!Hits.touched(player, row.hit(), path, target, row.throughWalls())) return false;
		struck.add(id);
		take(player, track, target, pass);
		hitbox.run(player, target, struck.size() == 1, null, row.blade() ? strike : Strike.NONE, values(track, player.level().getGameTime()), PlatformHelper.getInstance().stepBudget());
		return true;
	}

	private static List<Pass> reportable(Player player, Track track) {
		Playing playing = track.playing;
		long now = player.level().getGameTime();
		long latest = Math.min(now + 1, track.ended) + PlayerAttacks.slack(player);
		return playing.passes(seconds(playing, now - PlayerAttacks.lateSlack(player, playing)), seconds(playing, latest));
	}

	private static List<Pass> beforeJump(Player player, Track track) {
		Playing before = track.before;
		long now = player.level().getGameTime();
		if (before == null || now > track.jumped + PlayerAttacks.lateSlack(player, track.playing)) return List.of();
		int late = PlayerAttacks.lateSlack(player, before);
		return before.passes(seconds(before, track.jumped - late), seconds(before, now + PlayerAttacks.slack(player)));
	}

	private static boolean over(Entity entity, Track track) {
		return track.dead || !tracks(entity).contains(track) && !ENDED.getOrDefault(entity, List.of()).contains(track);
	}

	// a bit ahead, float lengths and speeds don't land on ticks
	public static double seconds(Playing playing, long now) {
		return playing.elapsed(now) * (double) playing.speed() / 20 + 1e-4;
	}

	public static void forget(Entity entity) {
		PLAYING.remove(entity);
		FADING.remove(entity);
		ENDED.remove(entity);
		ThrownRow.forget(entity);
		QuerySync.forget(entity);
	}

	public static void clear() {
		PLAYING.clear();
		FADING.clear();
		ENDED.clear();
		ThrownRow.clear();
		QuerySync.clear();
	}

	private Animator() {
	}
}
