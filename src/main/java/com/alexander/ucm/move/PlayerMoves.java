package com.alexander.ucm.move;

import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.anim.ThrownRow;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ScriptFunction;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class PlayerMoves {
	public static final int FADE = 3;
	public static final int END_FADE = 6;
	public static final int SLACK = 2;
	private static final int MAX_SLACK = 5;
	private static final int INTERPOLATION = 3;
	private static final int HITS_KEPT = 1000;
	private static final Map<Player, State> STATES = new HashMap<>();

	private static final class State {
		private final Map<ResourceLocation, Long> ready = new HashMap<>();
		private final Map<Integer, IntSet> hit = new HashMap<>();
		private final IntSet landed = new IntOpenHashSet();
		private final Int2IntMap swung = new Int2IntOpenHashMap();
		private final LongArrayList recent = new LongArrayList();
		private final Carry carry = new Carry();
		@Nullable
		private Timeline timeline;
		@Nullable
		private Timeline last;
		@Nullable
		private ResourceLocation animation;
		@Nullable
		private Weapon weapon;
		private int next;
		private long ended;
		private long started;
		private int sequence;
		private int played;
		private boolean starting;
		@Nullable
		private Move hitMove;
		@Nullable
		private Move.Phase hitPhase;
		@Nullable
		private Throw thrown;
		private boolean released;
	}

	private record MoveThrower(Player player) implements ThrownWeapon.Thrower {
		@Override
		public boolean flying(ThrownWeapon weapon) {
			State state = STATES.get(player);
			return state != null && state.thrown != null && state.thrown.entity == weapon && out(player, state);
		}

		@Override
		public boolean canHit(LivingEntity target, Vec3 from) {
			return Hits.canTarget(player, target) && Hits.seen(player, from, target.getBoundingBox());
		}

		@Override
		public void met(List<LivingEntity> targets, IntSet struck, Vec3 way) {
			thrownHit(player, targets, struck, way);
		}
	}

	private record Throw(ThrownWeapon entity, Timeline timeline, int sequence, int phase, @Nullable Weapon weapon) {
	}

	private static final class Landing {
		private final Timeline timeline;
		private final int sequence;
		private final int phase;
		private int count;
		private int freeze;
		private float shake;
		@Nullable
		private final Vec3 flight;

		private Landing(Timeline timeline, int sequence, int phase, @Nullable Vec3 flight) {
			this.timeline = timeline;
			this.sequence = sequence;
			this.phase = phase;
			this.flight = flight;
		}
	}

	private static int latency(Player player) {
		return player instanceof ServerPlayer serverPlayer ? serverPlayer.connection.latency() : 0;
	}

	private static int roundTrip(Player player) {
		return Math.min(Mth.positiveCeilDiv(latency(player), 50), Hits.MAX_REWIND);
	}

	public static int slack(Player player) {
		return Math.min(SLACK + latency(player) / 100, MAX_SLACK);
	}

	private static int behind(Player player, State state) {
		return state.sequence < 0 ? roundTrip(player) : 0;
	}

	private static int lateSlack(Player player, State state) {
		return slack(player) + behind(player, state);
	}

	public static int lateSlack(Player player, Playing playing) {
		return slack(player) + (playing.number() < 0 ? roundTrip(player) : 0);
	}

	public static boolean sameWeapon(Player player) {
		State state = STATES.get(player);
		return state != null && state.weapon == Scripts.current().moves().weapon(player);
	}

	@Nullable
	private static Timeline current(Player player, State state) {
		if (state.timeline != null) return state.timeline;
		if (state.weapon != Scripts.current().moves().weapon(player)) return null;
		return player.level().getGameTime() - state.ended <= lateSlack(player, state) ? state.last : null;
	}

	public static boolean start(Player player, Move move, int index, int sequence, int played) {
		Weapon weapon = Scripts.current().moves().weapon(player);
		if (weapon == null || !weapon.has(move, index)) return false;
		State state = STATES.computeIfAbsent(player, p -> new State());
		if (played < state.played) return false;
		long now = player.level().getGameTime();
		boolean chained = index == state.next && weapon == state.weapon && (state.timeline != null || now - state.ended <= weapon.comboReset() + SLACK);
		if (index != 0 && !chained) return false;
		return run(player, state, move, sequence, weapon, index + 1);
	}

	public static boolean key(Player player, Move move, int key, int sequence, int played) {
		Weapon weapon = Scripts.current().moves().weapon(player);
		if (weapon == null || !move.equals(weapon.keys().get(key))) return false;
		State state = STATES.computeIfAbsent(player, p -> new State());
		if (played < state.played) return false;
		return run(player, state, move, sequence, weapon, 0);
	}

	public static boolean branch(Player player, int from, int phase, int branch, int sequence, int played) {
		Weapon weapon = Scripts.current().moves().weapon(player);
		State state = STATES.computeIfAbsent(player, p -> new State());
		if (played < state.played) return false;
		if (from == 0) {
			if (weapon == null || branch < 0 || branch >= weapon.branches().size()) return false;
			Move.Branch taken = weapon.branches().get(branch);
			return enoughHits(player, state, taken.conditions()) && run(player, state, Scripts.current().moves().move(taken.move()), sequence, weapon, 0);
		}
		int early = slack(player), late = lateSlack(player, state);
		Timeline timeline = current(player, state);
		if (timeline == null || state.sequence != from || phase < 0 || phase >= timeline.move().phases().size()) return false;
		List<Move.Branch> branches = timeline.move().phases().get(phase).branches();
		if (branch < 0 || branch >= branches.size()) return false;
		Move.Branch taken = branches.get(branch);
		boolean onHit = taken.on() == Move.Trigger.HIT;
		if (onHit ? !state.landed.contains(phase) : !timeline.near(phase, early, late)) return false;
		int at = onHit ? state.swung.get(phase) - timeline.since(phase) : 0;
		if (timeline.progress(phase, at + early) < taken.after() || timeline.progress(phase, at - late) > taken.before()) return false;
		if (taken.on() == Move.Trigger.LAND && !grounded(player) || !enoughHits(player, state, taken.conditions())) return false;
		if (taken.move() == null) {
			if (state.timeline != null) end(player, state);
			return true;
		}
		if (replace(player, state, Scripts.current().moves().move(taken.move()), sequence, weapon, state.next)) return true;
		if (taken.on() == Move.Trigger.RELEASE && state.timeline == timeline) timeline.skip(phase);
		return false;
	}

	private static boolean enoughHits(Player player, State state, Move.Conditions conditions) {
		int wanted = conditions.recentHits(), size = state.recent.size();
		if (wanted == 0) return true;
		return size >= wanted && player.level().getGameTime() - state.recent.getLong(size - wanted) <= conditions.within() + roundTrip(player) + slack(player);
	}

	public static boolean grounded(Player player) {
		return player.onGround() || player.isInLiquid() || !player.level().noCollision(player, player.getBoundingBox().expandTowards(0, -1.5, 0));
	}

	public static boolean play(Player player, Move move) {
		return play(player, move, false);
	}

	public static boolean play(Player player, Move move, boolean force) {
		State state = STATES.computeIfAbsent(player, p -> new State());
		Timeline replaced = state.timeline;
		Weapon held = state.weapon;
		int before = state.sequence, next = state.next;
		Weapon weapon = Scripts.current().moves().weapon(player);
		int sequence = -(state.played + 1);
		if (!(force ? !threw(player) && replace(player, state, move, sequence, weapon, 0) : run(player, state, move, sequence, weapon, 0))) return false;
		if (state.timeline == null) {
			if (replaced == null) {
				state.weapon = held;
				state.next = next;
			} else if (player instanceof ServerPlayer serverPlayer) {
				PlatformHelper.getInstance().cancelMove(serverPlayer, before);
			}
			return true;
		}
		state.played++;
		if (player instanceof ServerPlayer serverPlayer) PlatformHelper.getInstance().playMove(serverPlayer, move.id(), state.played);
		return true;
	}

	public static boolean playing(Player player, @Nullable ResourceLocation id, @Nullable String phase) {
		State state = STATES.get(player);
		if (state == null) return false;
		Move move = state.hitMove;
		Move.Phase at = state.hitPhase;
		if (move == null) {
			if (state.timeline == null) return false;
			move = state.timeline.move();
			at = state.timeline.phase();
		}
		return (id == null || move.id().equals(id)) && (phase == null || phase.equals(at.name()));
	}

	private static boolean run(Player player, State state, Move move, int sequence, @Nullable Weapon weapon, int next) {
		if (threw(player) || state.timeline != null && !state.timeline.comboOpen(SLACK, SLACK + behind(player, state))) return false;
		return replace(player, state, move, sequence, weapon, next);
	}

	private static boolean replace(Player player, State state, Move move, int sequence, @Nullable Weapon weapon, int next) {
		if (state.starting || !player.isAlive() || player.isSpectator() || Hits.stunned(player)) return false;
		long now = player.level().getGameTime();
		if (state.ready.getOrDefault(move.id(), 0L) - SLACK > now) return false;
		if (state.timeline != null && move.cooldown() > 0 && state.timeline.move().id().equals(move.id())) return false;
		state.starting = true;
		try {
			if (!PlatformHelper.getInstance().canStart(player, move)) return false;
			if (state.timeline != null) end(player, state);
			state.timeline = new Timeline(move, Hits.attackSpeed(player, move));
			state.last = null;
			Animator.dropEndedMove(player);
			state.weapon = weapon;
			state.next = next;
			state.started = now;
			state.sequence = sequence;
			state.hit.clear();
			state.landed.clear();
			state.swung.clear();
			state.hitMove = null;
			state.released = false;
			player.resetAttackStrengthTicker();
			phaseStarted(player, state);
		} finally {
			state.starting = false;
		}
		return true;
	}

	public static void tick(Player player) {
		out(player);
		State state = STATES.get(player);
		if (state == null || state.timeline == null) return;
		if (!player.isAlive()) {
			end(player, state);
			return;
		}
		if (Scripts.current().moves().weapon(player) != state.weapon) {
			cancel(player, state);
			state.next = 0;
			return;
		}
		if (state.started != player.level().getGameTime()) advance(player, state);
		if (state.timeline != null) state.carry.tick(player, state.timeline.phase().carry(), state.timeline.move().carries(state.timeline.index()));
	}

	private static void advance(Player player, State state) {
		Timeline timeline = state.timeline;
		if (timeline.advance()) phaseStarted(player, state);
		else if (!timeline.done()) {
			script(timeline.move(), timeline.phase().tickScript(), player, null);
			if (state.timeline == timeline) release(player, state, timeline.index(), 1);
		}
		if (state.timeline == timeline && timeline.done()) {
			ResourceLocation animation = clear(player, state);
			if (animation != null) Animator.endToOthers(player, animation, END_FADE);
			if (state.timeline == null) state.last = timeline;
		}
	}

	public static void land(Player player, int sequence, int phase) {
		State state = STATES.get(player);
		if (state != null && state.timeline != null && state.sequence == sequence && state.timeline.near(phase, slack(player), lateSlack(player, state)) && grounded(player)) state.timeline.land(phase);
	}

	public static boolean softLanding(Player player) {
		State state = STATES.get(player);
		return state != null && state.timeline != null && state.timeline.landing(slack(player), lateSlack(player, state));
	}

	public static void hit(Player player, int sequence, int phase, List<Integer> targets) {
		if (!player.isAlive() || player.isSpectator()) return;
		State state = STATES.get(player);
		if (state == null || state.sequence != sequence) return;
		Timeline timeline = current(player, state);
		if (timeline == null || !timeline.near(phase, slack(player), lateSlack(player, state)) || timeline.move().phases().get(phase).hits().isEmpty()) return;
		state.swung.put(phase, timeline.since(phase));
		state.hitMove = timeline.move();
		state.hitPhase = timeline.move().phases().get(phase);
		try {
			strike(player, state, timeline, phase, targets);
		} finally {
			state.hitMove = null;
		}
	}

	private static void strike(Player player, State state, Timeline timeline, int phase, List<Integer> targets) {
		Timeline running = state.timeline;
		Landing landing = new Landing(timeline, state.sequence, phase, null);
		List<Move.Hit> hits = timeline.move().phases().get(phase).hits();
		float since = timeline.progress(phase, -lateSlack(player, state)), until = timeline.progress(phase, slack(player) + 1);
		List<List<Move.Area>> paths = new ArrayList<>();
		for (Move.Hit hit : hits) {
			if (!hit.active(since, until)) paths.add(List.of());
			else if (hit.thrown() != null) paths.add(List.of());
			else if (hit.area().shape() == Move.Shape.BLADE) paths.add(Hits.around(player, state.weapon, hit));
			else paths.add(hit.path(Math.max(since, hit.after()), Math.min(until, hit.before())));
		}
		IntSet struck = state.hit.computeIfAbsent(timeline.move().round(phase), round -> new IntOpenHashSet());
		for (int id : targets) {
			if (!(player.level().getEntity(id) instanceof LivingEntity target) || !Hits.canTarget(player, target)) continue;
			Move.Hit touched = touched(player, hits, paths, target, false);
			if (touched == null || !struck.add(id)) continue;
			land(player, state, landing, touched, target, struck.size() == 1);
			if (state.timeline != running || Hits.stunned(player)) break;
		}
		sendLanded(player, state, landing);
	}

	private static void thrownHit(Player player, List<LivingEntity> targets, IntSet struck, Vec3 flight) {
		State state = STATES.get(player);
		Throw thrown = state.thrown;
		Move.Hit hit = thrown.entity.hit();
		Landing landing = new Landing(thrown.timeline, thrown.sequence, thrown.phase, flight);
		state.hitMove = thrown.timeline.move();
		state.hitPhase = state.hitMove.phases().get(thrown.phase);
		try {
			for (LivingEntity target : targets) {
				if (!out(player, state)) break;
				if (!Hits.canTarget(player, target) || !struck.add(target.getId())) continue;
				land(player, state, landing, hit, target, struck.size() == 1);
			}
		} finally {
			state.hitMove = null;
		}
		landing.freeze = Math.max(landing.freeze, hit.freeze());
		landing.shake = Math.max(landing.shake, hit.shake());
		sendLanded(player, state, landing);
	}

	private static void land(Player player, State state, Landing landing, Move.Hit hit, LivingEntity target, boolean first) {
		Move move = landing.timeline.move();
		Move.Interrupt cuts = hit.interrupt() != null && Hits.open(target) ? hit.interrupt() : null;
		if (!Hits.attack(player, target, hit, first, landing.flight)) return;
		if (cuts != null) {
			landing.freeze = Math.max(landing.freeze, cuts.freeze());
			landing.shake = Math.max(landing.shake, cuts.shake());
		}
		if (state.sequence == landing.sequence) state.landed.add(landing.phase);
		state.recent.add(player.level().getGameTime());
		landing.count++;
		if (state.timeline == landing.timeline && move.carries(landing.phase) && Carry.canCarry(target)) {
			state.carry.add(player, target);
			if (player instanceof ServerPlayer serverPlayer) PlatformHelper.getInstance().carry(serverPlayer, landing.sequence, target.getId());
		}
		script(move, move.phases().get(landing.phase).hitScript(), player, target);
	}

	private static void sendLanded(Player player, State state, Landing landing) {
		state.recent.removeElements(0, Math.max(0, state.recent.size() - HITS_KEPT));
		if (landing.count > 0 && player instanceof ServerPlayer serverPlayer) PlatformHelper.getInstance().landed(serverPlayer, landing.sequence, landing.phase, landing.count, landing.freeze, landing.shake);
	}

	@Nullable
	private static Move.Hit touched(Player player, List<Move.Hit> hits, List<List<Move.Area>> paths, LivingEntity target, boolean throughWalls) {
		AABB box = target.getBoundingBox();
		for (int i = 0; i < hits.size(); i++) {
			if (touches(player, hits.get(i), paths.get(i), box, 0) && (throughWalls || Hits.seen(player, box))) return hits.get(i);
		}
		int behind = roundTrip(player) + INTERPOLATION + target.getType().updateInterval();
		List<AABB> past = Hits.past(target, player instanceof ServerPlayer ? Math.min(behind, PlatformHelper.getInstance().hitRewind()) : 0);
		for (int i = 0; i < hits.size(); i++) {
			Move.Hit hit = hits.get(i);
			List<Move.Area> path = paths.get(i);
			if (touches(player, hit, path, box, Hits.SLACK) && (throughWalls || Hits.seen(player, box))
				|| past.stream().anyMatch(was -> touches(player, hit, path, was, 0) && (throughWalls || Hits.seen(player, was)))) return hit;
		}
		return null;
	}

	public static boolean touched(Player player, Move.Hit hit, List<Move.Area> path, LivingEntity target, boolean throughWalls) {
		return touched(player, List.of(hit), List.of(path), target, throughWalls) != null;
	}

	private static boolean touches(Player player, Move.Hit hit, List<Move.Area> path, AABB box, double slack) {
		if (path.isEmpty()) return false;
		Move.Area area = path.getFirst();
		return (area.shape() != Move.Shape.BLADE || Hits.along(player, hit, area.range(), box, slack)) && Hits.touches(player, path, box.inflate(slack));
	}

	public static void interrupt(Player player) {
		Animator.dropEnded(player, null);
		State state = STATES.get(player);
		if (state == null || state.timeline == null) return;
		end(player, state);
		state.next = 0;
	}

	public static void stop(Player player) {
		Animator.dropEndedMove(player);
		State state = STATES.get(player);
		if (state == null || state.timeline == null) return;
		cancel(player, state);
		state.next = 0;
	}

	public static boolean winding(Player player) {
		Timeline timeline = timeline(player);
		if (timeline == null) return false;
		List<Move.Phase> phases = timeline.move().phases();
		for (int i = 0; i < phases.size(); i++) {
			if (!phases.get(i).hits().isEmpty()) return timeline.index() < i;
		}
		return false;
	}

	@Nullable
	public static Timeline timeline(Player player) {
		State state = STATES.get(player);
		return state == null ? null : state.timeline;
	}

	public static int left(Player player) {
		Timeline timeline = timeline(player);
		return timeline == null ? 0 : timeline.left();
	}

	private static void phaseStarted(Player player, State state) {
		Timeline timeline = state.timeline;
		Move.Phase phase = timeline.phase();
		ResourceLocation id = phase.played();
		if (id != null) {
			if (state.animation != null) {
				if (state.animation.equals(id)) Animator.finish(player, id);
				else Animator.stopToOthers(player, state.animation, FADE);
			}
			if (state.timeline != timeline) return;
			Animator.playToOthers(player, Scripts.current().animation(id), FADE, END_FADE, phase.firstPerson(), phase.model(), state.sequence);
			state.animation = id;
		}
		if (phase.sound() != null) phase.sound().play(player);
		script(timeline.move(), phase.startScript(), player, null);
		if (state.timeline == timeline) script(timeline.move(), phase.tickScript(), player, null);
		if (state.timeline == timeline) release(player, state, timeline.index(), 1);
	}

	public static void release(Player player, int sequence, int phase) {
		State state = STATES.get(player);
		if (state != null && state.timeline != null && state.sequence == sequence && state.timeline.near(phase, slack(player), lateSlack(player, state))) release(player, state, phase, slack(player) + 1);
	}

	private static void release(Player player, State state, int phase, int ahead) {
		if (state.released) return;
		Timeline timeline = state.timeline;
		for (Move.Hit hit : timeline.move().phases().get(phase).hits()) {
			if (hit.thrown() == null || hit.after() > timeline.progress(phase, ahead)) continue;
			state.released = true;
			if (Hits.held(player, InteractionHand.MAIN_HAND).isEmpty() || threw(player)) return;
			state.swung.put(phase, timeline.since(phase));
			ThrownWeapon weapon = new ThrownWeapon(player, hit, new MoveThrower(player));
			if (player.level().addFreshEntity(weapon)) state.thrown = new Throw(weapon, timeline, state.sequence, phase, state.weapon);
			return;
		}
	}

	private static boolean out(Player player, State state) {
		Throw thrown = state.thrown;
		if (thrown == null) return false;
		if (thrown.entity.lasts() && Scripts.current().moves().weapon(player) == thrown.weapon) return true;
		thrown.entity.discard();
		state.thrown = null;
		return false;
	}

	@Nullable
	private static ThrownWeapon out(Player player) {
		State state = STATES.get(player);
		return state != null && out(player, state) ? state.thrown.entity : ThrownRow.out(player);
	}

	public static boolean threw(Player player) {
		return out(player) != null;
	}

	public static void recall(Player player) {
		ThrownWeapon weapon = out(player);
		if (weapon != null) weapon.recall();
	}

	private static void script(Move move, @Nullable ResourceLocation id, Player player, @Nullable LivingEntity target) {
		if (id == null) return;
		ScriptFunction function = Scripts.current().function(id);
		Object[] args = new Object[function.params().size()];
		int i = 0;
		for (String name : function.params().keySet()) args[i++] = name.equals("target") ? target : player;
		try {
			function.invoke(new Ctx(0, PlatformHelper.getInstance().stepBudget()), args);
		} catch (ScriptException e) {
			Scripts.current().moves().fail(move.id(), e.getMessage());
		}
	}

	private static void end(Player player, State state) {
		ResourceLocation animation = clear(player, state);
		if (animation != null) Animator.stopToOthers(player, animation, END_FADE);
	}

	@Nullable
	private static ResourceLocation clear(Player player, State state) {
		Move move = state.timeline.move();
		state.ended = player.level().getGameTime();
		if (move.cooldown() > 0) state.ready.put(move.id(), state.ended + move.cooldown());
		ResourceLocation animation = state.animation;
		state.carry.clear();
		state.timeline = null;
		state.animation = null;
		return animation;
	}

	private static void cancel(Player player, State state) {
		int sequence = state.sequence;
		end(player, state);
		if (sequence >= -state.played && player instanceof ServerPlayer serverPlayer) PlatformHelper.getInstance().cancelMove(serverPlayer, sequence);
	}

	public static void endAll() {
		STATES.forEach((player, state) -> {
			if (state.timeline != null) cancel(player, state);
		});
	}

	public static void forget(Player player) {
		STATES.remove(player);
	}

	private PlayerMoves() {
	}
}
