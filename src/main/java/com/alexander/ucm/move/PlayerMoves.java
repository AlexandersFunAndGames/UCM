package com.alexander.ucm.move;

import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ScriptFunction;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
	private static final int SLACK = 2;
	private static final Map<Player, State> STATES = new HashMap<>();

	private static final class State {
		private final Map<ResourceLocation, Long> ready = new HashMap<>();
		private final Map<Integer, IntSet> hit = new HashMap<>();
		private final IntSet landed = new IntOpenHashSet();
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
	}

	public static boolean start(Player player, Move move, int index, int sequence, int played) {
		Weapon weapon = Scripts.current().moves().weapon(player.getMainHandItem());
		if (weapon == null || !weapon.has(move, index)) return false;
		State state = STATES.computeIfAbsent(player, p -> new State());
		if (played < state.played) return false;
		long now = player.level().getGameTime();
		boolean chained = index == state.next && weapon == state.weapon && (state.timeline != null || now - state.ended <= weapon.comboReset() + SLACK);
		if (index != 0 && !chained) return false;
		return run(player, state, move, sequence, weapon, index + 1);
	}

	public static boolean key(Player player, Move move, int key, int sequence, int played) {
		Weapon weapon = Scripts.current().moves().weapon(player.getMainHandItem());
		if (weapon == null || !move.equals(weapon.keys().get(key))) return false;
		State state = STATES.computeIfAbsent(player, p -> new State());
		if (played < state.played) return false;
		return run(player, state, move, sequence, weapon, 0);
	}

	public static boolean branch(Player player, int from, int phase, int branch, int sequence, int played) {
		Weapon weapon = Scripts.current().moves().weapon(player.getMainHandItem());
		if (weapon == null) return false;
		State state = STATES.computeIfAbsent(player, p -> new State());
		if (played < state.played) return false;
		if (from == 0) {
			if (branch < 0 || branch >= weapon.branches().size()) return false;
			return run(player, state, Scripts.current().moves().move(weapon.branches().get(branch).move()), sequence, weapon, 0);
		}
		Timeline timeline = state.timeline != null ? state.timeline : player.level().getGameTime() - state.ended <= SLACK && late(player, state) ? state.last : null;
		if (timeline == null || state.sequence != from || phase < 0 || phase >= timeline.move().phases().size()) return false;
		List<Move.Branch> branches = timeline.move().phases().get(phase).branches();
		if (branch < 0 || branch >= branches.size()) return false;
		Move.Branch taken = branches.get(branch);
		if (taken.on() != Move.Trigger.HIT && !timeline.near(phase, SLACK)) return false;
		if (taken.on() == Move.Trigger.HIT && !state.landed.contains(phase)) {
			if (state.timeline != null) end(player, state);
			state.next = 0;
			return false;
		}
		if (state.timeline != null) end(player, state);
		if (taken.move() == null) return true;
		return run(player, state, Scripts.current().moves().move(taken.move()), sequence, weapon, state.next);
	}

	public static boolean play(Player player, Move move) {
		return play(player, move, false);
	}

	public static boolean play(Player player, Move move, boolean force) {
		State state = STATES.computeIfAbsent(player, p -> new State());
		if (state.starting || state.timeline != null && state.started == player.level().getGameTime()) return false;
		Weapon weapon = Scripts.current().moves().weapon(player.getMainHandItem());
		int sequence = -(state.played + 1);
		state.starting = true;
		boolean ran = force ? replace(player, state, move, sequence, weapon, 0) : run(player, state, move, sequence, weapon, 0);
		state.starting = false;
		if (!ran) return false;
		state.played++;
		if (player instanceof ServerPlayer serverPlayer) {
			PlatformHelper.getInstance().playMove(serverPlayer, move.id(), state.played);
			if (state.timeline == null) PlatformHelper.getInstance().cancelMove(serverPlayer, sequence);
		}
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
		if (state.timeline != null && !state.timeline.comboOpen(SLACK)) return false;
		return replace(player, state, move, sequence, weapon, next);
	}

	private static boolean replace(Player player, State state, Move move, int sequence, @Nullable Weapon weapon, int next) {
		if (!player.isAlive() || player.isSpectator() || Hits.stunned(player)) return false;
		long now = player.level().getGameTime();
		if (state.ready.getOrDefault(move.id(), 0L) - SLACK > now) return false;
		if (state.timeline != null) {
			if (move.cooldown() > 0 && state.timeline.move().id().equals(move.id())) return false;
		}
		if (!PlatformHelper.getInstance().canStart(player, move)) return false;
		if (state.timeline != null) end(player, state);
		state.timeline = new Timeline(move, player.getAttributeValue(Attributes.ATTACK_SPEED));
		state.last = null;
		state.weapon = weapon;
		state.next = next;
		state.started = now;
		state.sequence = sequence;
		state.hit.clear();
		state.landed.clear();
		player.resetAttackStrengthTicker();
		phaseStarted(player, state);
		return true;
	}

	public static void tick(Player player) {
		State state = STATES.get(player);
		if (state == null || state.timeline == null) return;
		if (!player.isAlive()) {
			end(player, state);
			return;
		}
		if (Scripts.current().moves().weapon(player.getMainHandItem()) != state.weapon) {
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
		else if (!timeline.done()) script(timeline.move(), timeline.phase().tickScript(), player, null);
		if (state.timeline == timeline && timeline.done()) {
			end(player, state);
			state.last = timeline;
		}
	}

	public static void land(Player player, int sequence, int phase) {
		State state = STATES.get(player);
		if (state != null && state.timeline != null && state.sequence == sequence && state.timeline.near(phase, SLACK)) state.timeline.land(phase);
	}

	public static boolean softLanding(@Nullable Timeline timeline) {
		return timeline != null && timeline.landing(SLACK);
	}

	private static boolean late(Player player, State state) {
		return state.weapon == Scripts.current().moves().weapon(player.getMainHandItem());
	}

	public static void hit(Player player, int sequence, int phase, List<Integer> targets) {
		if (!player.isAlive() || player.isSpectator()) return;
		State state = STATES.get(player);
		if (state == null || state.sequence != sequence) return;
		Timeline running = state.timeline;
		Timeline timeline = running != null ? running : player.level().getGameTime() - state.ended <= SLACK && late(player, state) ? state.last : null;
		if (timeline == null) return;
		if (!timeline.near(phase, SLACK)) return;
		Move.Phase hitPhase = timeline.move().phases().get(phase);
		List<Move.Hit> hits = hitPhase.hits();
		if (hits.isEmpty()) return;
		float since = timeline.progress(phase, -SLACK), until = timeline.progress(phase, SLACK + 1);
		List<List<Move.Area>> paths = new ArrayList<>();
		for (Move.Hit hit : hits) {
			if (!hit.active(since, until)) paths.add(List.of());
			else if (hit.area().shape() == Move.Shape.BLADE) paths.add(List.of(new Move.Area(Move.Shape.BLADE, Hits.reach(player, state.weapon, hit), 0, Vec3.ZERO, Vec3.ZERO, 0)));
			else paths.add(hit.path(Math.max(since, hit.start()), Math.min(until, hit.end())));
		}
		IntSet struck = state.hit.computeIfAbsent(timeline.move().round(phase), round -> new IntOpenHashSet());
		int count = 0;
		int freeze = 0;
		float shake = 0;
		state.hitMove = timeline.move();
		state.hitPhase = hitPhase;
		for (int id : targets) {
			if (!(player.level().getEntity(id) instanceof LivingEntity target) || !Hits.canTarget(player, target)) continue;
			Move.Hit touched = touched(player, hits, paths, target);
			if (touched == null || !Hits.seen(player, target) || !struck.add(id)) continue;
			Move.Interrupt cuts = touched.interrupt() != null && Hits.open(target) ? touched.interrupt() : null;
			if (!Hits.attack(player, target, touched, struck.size() == 1)) continue;
			if (cuts != null) {
				freeze = Math.max(freeze, cuts.freeze());
				shake = Math.max(shake, cuts.shake());
			}
			state.landed.add(phase);
			count++;
			if (state.timeline == timeline && timeline.move().carries(phase) && Carry.canCarry(target)) {
				state.carry.add(player, target);
				if (player instanceof ServerPlayer serverPlayer) PlatformHelper.getInstance().carry(serverPlayer, sequence, id);
			}
			script(timeline.move(), hitPhase.hitScript(), player, target);
			if (state.timeline != running) break;
		}
		state.hitMove = null;
		if (count > 0 && player instanceof ServerPlayer serverPlayer) PlatformHelper.getInstance().landed(serverPlayer, sequence, phase, count, freeze, shake);
	}

	@Nullable
	private static Move.Hit touched(Player player, List<Move.Hit> hits, List<List<Move.Area>> paths, LivingEntity target) {
		AABB box = target.getBoundingBox();
		Move.Hit loose = null;
		for (int i = 0; i < hits.size(); i++) {
			List<Move.Area> path = paths.get(i);
			Move.Hit hit = hits.get(i);
			if (path.isEmpty()) continue;
			boolean blade = path.getFirst().shape() == Move.Shape.BLADE;
			double reach = path.getFirst().range();
			if ((!blade || Hits.along(player, hit, reach, box, 0)) && Hits.touches(player, path, box)) return hit;
			if (loose == null && (!blade || Hits.along(player, hit, reach, box, Hits.SLACK)) && Hits.touches(player, path, box.inflate(Hits.SLACK))) loose = hit;
		}
		return loose;
	}

	public static void interrupt(Player player) {
		State state = STATES.get(player);
		if (state == null || state.timeline == null) return;
		end(player, state);
		state.next = 0;
	}

	public static void stop(Player player) {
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

	private static void phaseStarted(Player player, State state) {
		Timeline timeline = state.timeline;
		Move.Phase phase = timeline.phase();
		ResourceLocation id = phase.played();
		if (id != null) {
			if (state.animation != null && !state.animation.equals(id)) Animator.stopToOthers(player, state.animation, FADE);
			Animator.playToOthers(player, Scripts.current().animation(id), FADE, END_FADE, phase.firstPerson(), phase.model());
			state.animation = id;
		}
		if (phase.sound() != null) phase.sound().play(player);
		script(timeline.move(), phase.startScript(), player, null);
		if (state.timeline == timeline) script(timeline.move(), phase.tickScript(), player, null);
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
		Move move = state.timeline.move();
		state.ended = player.level().getGameTime();
		if (move.cooldown() > 0) state.ready.put(move.id(), state.ended + move.cooldown());
		if (state.animation != null) Animator.stopToOthers(player, state.animation, END_FADE);
		state.carry.clear();
		state.timeline = null;
		state.animation = null;
	}

	private static void cancel(Player player, State state) {
		end(player, state);
		if (player instanceof ServerPlayer serverPlayer) PlatformHelper.getInstance().cancelMove(serverPlayer, state.sequence);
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
