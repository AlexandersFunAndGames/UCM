package com.alexander.ucm.attack;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationWindow;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.Pass;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.PlayerMoves;
import com.alexander.ucm.platform.PlatformHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class PlayerAttacks {
	private static final Map<Player, State> STATES = new HashMap<>();
	private static final int LOOKBACK = 20;

	public static final class Run {
		private final Attack attack;
		private final int sequence;
		@Nullable
		private Playing playing;
		private long landedAt = -1;
		private long landedFrom = -1;

		private Run(Attack attack, int sequence) {
			this.attack = attack;
			this.sequence = sequence;
		}

		public int sequence() {
			return sequence;
		}
	}

	private record Request(Attack attack, int sequence, int held, long until) {
	}

	private static final class State implements Chain {
		private final Player player;
		private final Map<ResourceLocation, Long> ready = new HashMap<>();
		@Nullable
		private Run running;
		@Nullable
		private Run ended;
		private long endedAt;
		@Nullable
		private Request waiting;
		private int sequence;
		private long startedAt = -1;
		private int played;
		private int told;
		private boolean starting;

		private State(Player player) {
			this.player = player;
		}

		@Override
		@Nullable
		public Current current() {
			return current(0);
		}

		@Nullable
		private Current current(int back) {
			if (running != null) return new Current(running.attack.id(), !almostOver());
			if (ended == null || windows(ended).stream().noneMatch(w -> open(w, back))) return null;
			return new Current(ended.attack.id(), false);
		}

		@Nullable
		private Run run() {
			return running != null ? running : ended;
		}

		private boolean almostOver() {
			Animation animation = running.playing.animation();
			return animation.loop() != Animation.Loop.LOOP && Animator.seconds(running.playing, player.level().getGameTime() + PlayerMoves.slack(player)) >= animation.length();
		}

		@Override
		public boolean open(String window) {
			return open(window, 0);
		}

		private boolean open(String window, int back) {
			Run run = run();
			return run != null && windows(run).stream().anyMatch(w -> w.name().equals(window) && open(w, back));
		}

		private boolean open(AnimationWindow window, int back) {
			Playing playing = run().playing;
			long now = player.level().getGameTime();
			int late = Math.max(PlayerMoves.lateSlack(player, playing), back);
			if (running == null && window.to() >= playing.animation().length() && now - endedAt <= window.linger() + late) return true;
			for (Pass pass : Pass.between(playing.animation(), Animator.seconds(playing, now - late), Animator.seconds(playing, now + PlayerMoves.slack(player)))) {
				if (pass.to() >= window.from() && pass.from() <= window.to()) return true;
			}
			return false;
		}

		@Override
		public boolean coolingDown(ResourceLocation attack) {
			if (running != null && running.attack.cooldown() > 0 && running.attack.id().equals(attack)) return true;
			return ready.getOrDefault(attack, 0L) - PlayerMoves.slack(player) > player.level().getGameTime();
		}
	}

	private record SinceHit(State state) implements Chain {
		@Override
		@Nullable
		public Current current() {
			return state.current(back());
		}

		@Override
		public boolean open(String window) {
			return state.open(window, back());
		}

		@Override
		public boolean coolingDown(ResourceLocation attack) {
			return state.coolingDown(attack);
		}

		private int back() {
			Run run = state.run();
			return run == null || run.landedAt < 0 ? 0 : (int) Math.min(state.player.level().getGameTime() - run.landedFrom, LOOKBACK);
		}
	}

	private static List<AnimationWindow> windows(Run run) {
		return run.playing == null ? List.of() : Scripts.current().animationWindows().getOrDefault(run.playing.animation().id(), List.of());
	}

	public static void request(Player player, ResourceLocation id, int sequence, int held, int played) {
		State state = STATES.computeIfAbsent(player, State::new);
		if (sequence <= state.sequence) {
			refuse(state, id, sequence);
			return;
		}
		state.sequence = sequence;
		if (state.waiting != null) refuse(state, state.waiting.attack.id(), state.waiting.sequence);
		state.waiting = null;
		if (played < state.told) {
			refuse(state, id, sequence);
			return;
		}
		Attack attack = Scripts.current().attacks().attack(id);
		if (attack == null || attack.input() == null) {
			deny(state, id, sequence);
			return;
		}
		state.waiting = new Request(attack, sequence, held, player.level().getGameTime() + PlayerMoves.slack(player));
		answer(player, state);
	}

	private static void answer(Player player, State state) {
		if (state.startedAt == player.level().getGameTime()) return;
		Request request = state.waiting;
		Attack attack = request.attack;
		boolean free = Scripts.current().moves().weapon(player) == null && !PlayerMoves.threw(player);
		boolean onHit = attack.input() == Move.Trigger.HIT;
		boolean may = free && player.isAlive() && !player.isSpectator() && !Hits.stunned(player) && attack.fits(player) && attack.ready(onHit ? new SinceHit(state) : state);
		if (may && onHit) may = state.run().landedAt >= 0;
		if (may && (attack.input() == Move.Trigger.LAND && !PlayerMoves.grounded(player) || !attack.canStart(player, request.held))) {
			if (player.level().getGameTime() < request.until) return;
			may = false;
		}
		state.waiting = null;
		if (may && start(player, state, attack, request.sequence)) state.startedAt = player.level().getGameTime();
		else deny(state, attack.id(), request.sequence);
	}

	private static void deny(State state, ResourceLocation attack, int sequence) {
		refuse(state, attack, sequence);
		stop(state.player);
	}

	public static boolean play(Player player, Attack attack, boolean force) {
		State state = STATES.computeIfAbsent(player, State::new);
		if (state.starting || !player.isAlive() || player.isSpectator() || Hits.stunned(player) || PlayerMoves.threw(player)) return false;
		if (!attack.fits(player) || !force && !attack.ready(state) || !attack.canStart(player, 0)) return false;
		Run replaced = state.running;
		int sequence = -(state.played + 1);
		if (!start(player, state, attack, sequence)) return false;
		state.played++;
		if (state.waiting != null) refuse(state, state.waiting.attack.id(), state.waiting.sequence);
		state.waiting = null;
		if (state.running != null && state.running.sequence == sequence) {
			state.told = state.played;
			if (player instanceof ServerPlayer serverPlayer) PlatformHelper.getInstance().playAttack(serverPlayer, attack.id(), sequence);
			if (state.running.landedAt >= 0) tellLanded(player, state.running);
		} else if (replaced != null) {
			refuse(state, replaced.attack.id(), replaced.sequence);
		}
		return true;
	}

	private static void refuse(State state, ResourceLocation attack, int sequence) {
		if (!(state.player instanceof ServerPlayer player)) return;
		long left = state.ready.getOrDefault(attack, 0L) - player.level().getGameTime();
		PlatformHelper.getInstance().cancelAttack(player, sequence, (int) Math.max(left, 0));
	}

	private static boolean start(Player player, State state, Attack attack, int sequence) {
		state.starting = true;
		try {
			if (!PlatformHelper.getInstance().canStart(player, attack)) return false;
			if (state.running != null) end(player, state);
			Animator.dropEndedMove(player);
			Run run = new Run(attack, sequence);
			state.running = run;
			state.ended = null;
			player.resetAttackStrengthTicker();
			attack.start().run(player, attack.animation() == null ? null : run);
			if (state.running == run && run.playing == null) {
				close(player, state);
				if (attack.animation() != null) refuse(state, attack.id(), sequence);
			}
		} finally {
			state.starting = false;
		}
		return true;
	}

	public static void stop(Player player) {
		State state = STATES.get(player);
		if (state != null && state.running != null) cancel(player, state);
	}

	public static void stopRow(Player player, ResourceLocation id, int number, int index) {
		State state = STATES.get(player);
		if (state == null || !player.isAlive() || Scripts.current().animationStops().getOrDefault(id, List.of()).stream().noneMatch(row -> row.index() == index)) return;
		Request waiting = state.waiting;
		if (waiting != null && waiting.sequence == number) {
			Attack.Play play = waiting.attack.animation();
			if (play == null || !play.animation().equals(id)) return;
			state.waiting = null;
			if (state.running != null) end(player, state);
		} else if (state.running != null && state.running.sequence == number && state.running.playing.animation().id().equals(id)) {
			end(player, state);
		}
	}

	public static boolean playing(Player player, @Nullable ResourceLocation id) {
		State state = STATES.get(player);
		return state != null && state.running != null && (id == null || state.running.attack.id().equals(id));
	}

	@Nullable
	public static Run current(Player player) {
		State state = STATES.get(player);
		return state == null || state.running == null && state.current() == null ? null : state.run();
	}

	public static void landed(Player player, Run run) {
		long now = player.level().getGameTime();
		if (run.landedAt == now) return;
		if (run.landedAt < 0 || now - run.landedAt > LOOKBACK) run.landedFrom = now;
		run.landedAt = now;
		if (-run.sequence <= STATES.get(player).told) tellLanded(player, run);
	}

	private static void tellLanded(Player player, Run run) {
		double seconds = run.playing == null ? 0 : Animator.seconds(run.playing, run.landedAt);
		if (player instanceof ServerPlayer serverPlayer) PlatformHelper.getInstance().attackLanded(serverPlayer, run.sequence, seconds);
	}

	public static boolean winding(Player player) {
		State state = STATES.get(player);
		if (state == null || state.running == null || state.running.playing == null) return false;
		Playing playing = state.running.playing;
		double now = Animator.seconds(playing, player.level().getGameTime());
		double at = Pass.between(playing.animation(), now, now).getFirst().to();
		return windows(state.running).stream().anyMatch(window -> window.name().equals(Attack.WINDUP) && at >= window.from() && at <= window.to());
	}

	public static void playOwn(Player player, Run run, Playing playing, Map<String, Object> values) {
		if (STATES.get(player).running != run) return;
		run.playing = playing;
		Animator.playToOthers(player, playing, values, run.attack);
	}

	public static void jumped(Player player, Playing from, Playing to) {
		State state = STATES.get(player);
		if (state != null && state.running != null && state.running.playing == from) state.running.playing = to;
	}

	public static void tick(Player player) {
		State state = STATES.get(player);
		if (state == null) return;
		if (state.running != null) check(player, state);
		if (state.waiting != null) answer(player, state);
	}

	private static void check(Player player, State state) {
		Playing playing = state.running.playing;
		Animation animation = playing.animation();
		if (!player.isAlive() || !Animator.has(player, playing)) {
			end(player, state);
		} else if (!state.running.attack.fits(player)) {
			cancel(player, state);
		} else if (animation.loop() != Animation.Loop.LOOP && Animator.seconds(playing, player.level().getGameTime()) >= animation.length()) {
			state.ended = close(player, state);
			if (animation.loop() == Animation.Loop.HOLD) Animator.endToOthers(player, animation.id(), playing.fadeOut());
			else Animator.end(player, animation.id());
		}
	}

	private static Run close(Player player, State state) {
		Run run = state.running;
		state.running = null;
		state.endedAt = player.level().getGameTime();
		if (run.attack.cooldown() > 0) state.ready.put(run.attack.id(), state.endedAt + run.attack.cooldown());
		return run;
	}

	private static void end(Player player, State state) {
		Playing playing = close(player, state).playing;
		if (playing != null && Animator.has(player, playing)) Animator.stopToOthers(player, playing.animation().id(), PlayerMoves.FADE);
	}

	private static void cancel(Player player, State state) {
		Run run = state.running;
		end(player, state);
		refuse(state, run.attack.id(), run.sequence);
	}

	public static void interrupt(Player player) {
		State state = STATES.get(player);
		if (state != null && state.running != null) end(player, state);
	}

	public static void endAll() {
		STATES.forEach((player, state) -> {
			if (state.waiting != null) refuse(state, state.waiting.attack.id(), state.waiting.sequence);
			state.waiting = null;
			if (state.running != null) cancel(player, state);
			state.ended = null;
			Animator.dropEndedMove(player);
		});
	}

	public static void forget(Player player) {
		STATES.remove(player);
	}

	private PlayerAttacks() {
	}
}
