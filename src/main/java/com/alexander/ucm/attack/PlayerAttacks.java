package com.alexander.ucm.attack;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationSkip;
import com.alexander.ucm.anim.AnimationWindow;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.Pass;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.anim.ThrownRow;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.state.StateFile;
import com.alexander.ucm.state.States;
import net.minecraft.Util;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class PlayerAttacks {
	private static final Map<Player, State> STATES = new HashMap<>();
	// kept by uuid so relogging doesn't clear them
	private static final Map<UUID, Map<ResourceLocation, Long>> COOLDOWNS = new HashMap<>();
	private static final int LOOKBACK = 20;
	public static final int FADE = 3;
	// ticks, packets arrive a bit off the client timeline
	public static final int SLACK = 2;
	private static final int MAX_SLACK = 5;

	public static final class Run {
		private final Attack attack;
		private final int sequence;
		@Nullable
		private Playing playing;
		private long landedAt = -1;
		// a request for the first close hit can arrive after a later one
		private long landedFrom = -1;

		private Run(Attack attack, int sequence) {
			this.attack = attack;
			this.sequence = sequence;
		}

		public int sequence() {
			return sequence;
		}
	}

	// millis, clients keep ticking at full speed when the server lags
	private static final class Press {
		private final long at;
		@Nullable
		private Long up;
		private boolean used;

		private Press(long at) {
			this.at = at;
		}
	}

	private record Request(Attack attack, int sequence, int held, @Nullable Press press, long until) {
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
		@Nullable
		private Press press;
		private int released;
		@Nullable
		private Run charging;
		private long vanillaUntil = -1;
		@Nullable
		private ItemStack vanillaItem;

		private State(Player player) {
			this.player = player;
			ready.putAll(COOLDOWNS.getOrDefault(player.getUUID(), Map.of()));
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
			long soon = player.level().getGameTime() + slack(player);
			return soon >= running.playing.ends()
				|| animation.loop() != Animation.Loop.LOOP && Animator.seconds(running.playing, soon) >= animation.length();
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
			int late = Math.max(lateSlack(player, playing), back);
			if (running == null && window.to() >= playing.animation().length() && playing.endsPast(window.from())
				&& now - endedAt <= window.linger() + late) return true;
			for (Pass pass : playing.passes(Animator.seconds(playing, now - late), Animator.seconds(playing, now + slack(player)))) {
				if (pass.to() >= window.from() && pass.from() <= window.to()) return true;
			}
			return false;
		}

		@Override
		public boolean coolingDown(ResourceLocation attack) {
			if (running != null && running.attack.cooldown() > 0 && running.attack.id().equals(attack)) return true;
			return ready.getOrDefault(attack, 0L) - slack(player) > player.level().getGameTime();
		}
	}

	// the client hears of the hit late, the window may have closed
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

	private static int latency(Player player) {
		return player instanceof ServerPlayer serverPlayer ? serverPlayer.connection.latency() : 0;
	}

	public static int roundTrip(Player player) {
		return Math.min(Mth.positiveCeilDiv(latency(player), 50), Hits.MAX_REWIND);
	}

	public static int slack(Player player) {
		return Math.min(SLACK + latency(player) / 100, MAX_SLACK);
	}

	public static int lateSlack(Player player, Playing playing) {
		return slack(player) + (playing.late() ? roundTrip(player) : 0);
	}

	public static boolean grounded(Player player) {
		return player.onGround() || player.isInLiquid() || !player.level().noCollision(player, player.getBoundingBox().expandTowards(0, -1.5, 0));
	}

	public static boolean walled(Player player) {
		AABB box = player.getBoundingBox();
		// stairs and slabs are no wall, except in the air where nobody steps up
		double step = player.onGround() ? player.maxUpStep() : 0.01;
		AABB around = box.inflate(0.5, 0, 0.5).setMinY(Math.min(box.minY + step, box.maxY - 0.1));
		return !player.level().noCollision(player, around);
	}

	public static void request(Player player, ResourceLocation id, int sequence, int held, int played) {
		State state = STATES.computeIfAbsent(player, State::new);
		if (sequence <= state.sequence) {
			refuse(state, id, sequence);
			return;
		}
		state.sequence = sequence;
		refuseWaiting(state);
		Attack attack = Scripts.current().attacks().attack(id);
		// only hold and release attacks have a hold, a press counts for one hold attack, even a refused one
		Press press = null;
		if (attack != null && Move.Trigger.HOLD.equals(attack.input()) && state.press != null && state.press.up == null && !state.press.used) {
			press = state.press;
			press.used = true;
		}
		// a script attack the client hasn't seen is about to replace this
		if (played < state.told) {
			refuse(state, id, sequence);
			return;
		}
		if (attack == null || attack.input() == null) {
			deny(state, id, sequence);
			return;
		}
		int seen = 0;
		if (attack.input().equals(Move.Trigger.RELEASE)) {
			seen = state.released;
			state.released = 0;
		}
		state.waiting = new Request(attack, sequence, Math.min(held, press == null ? seen : held), press, player.level().getGameTime() + slack(player));
		answer(player, state);
	}

	public static void hold(Player player, boolean down, long at) {
		State state = STATES.computeIfAbsent(player, State::new);
		stopCharging(player, state);
		if (down) {
			state.press = new Press(at);
		} else if (state.press != null && state.press.up == null) {
			state.press.up = at;
			// the client can keep a release for later, short clicks after it don't replace it
			state.released = Math.max(state.released, ticksHeld(state.press) + slack(player));
		}
	}

	// the client counts the tick of the press too
	private static int ticksHeld(Press press) {
		long end = press.up == null ? Util.getMillis() : press.up;
		return (int) ((end - press.at) / 50) + 1;
	}

	private static boolean able(Player player) {
		return !ThrownRow.threw(player) && player.isAlive() && !player.isSpectator() && !Hits.stunned(player);
	}

	// only for the ones a player starts, scripts can still play attacks
	private static boolean prevented(Player player) {
		return States.prevents(player, StateFile.Prevents.ATTACK);
	}

	// for a click the client already made as a normal one
	public static boolean vanillaAttack(Player player) {
		State state = STATES.computeIfAbsent(player, State::new);
		if (!able(player) || prevented(player) || !AttackBlockers.allows(player)) return false;
		noteVanilla(player, state);
		return player.level().getGameTime() <= state.vanillaUntil;
	}

	// kept for a few ticks, the condition can change before the click arrives
	private static void noteVanilla(Player player, State state) {
		ItemStack held = Hits.held(player, InteractionHand.MAIN_HAND);
		if (held != state.vanillaItem) state.vanillaUntil = -1;
		if (!Scripts.current().attacks().leavesVanilla(player, Move.Trigger.CLICK, 0, state)) return;
		state.vanillaItem = held;
		state.vanillaUntil = player.level().getGameTime() + slack(player);
	}

	// no slack on this hold, it's only for show and short clicks would flash
	private static void charge(Player player, State state) {
		Press press = state.press;
		boolean holds = press != null && press.up == null && !press.used && able(player) && !prevented(player) && AttackBlockers.allows(player);
		int held = holds ? ticksHeld(press) : 0;
		Attack attack = holds ? Scripts.current().attacks().charging(player, held, state) : null;
		if (attack == (state.charging == null ? null : state.charging.attack)) return;
		stopCharging(player, state);
		if (attack == null) return;
		Run run = new Run(attack, Playing.CHARGING);
		state.charging = run;
		Map<String, Object> values = Map.of("held", (double) held);
		try {
			Playing playing = Animator.workOut(player, Playing.charging(Scripts.current().animation(attack.charging().animation()),
				player.level().getGameTime(), attack.charging().firstPerson()), values);
			// working out the values can have started an attack
			if (state.charging != run) return;
			run.playing = playing;
			Animator.playToOthers(player, playing, values, attack);
			// the player's own client plays it itself but can't work out rows
			if (state.charging == run && playing.rows() != null) tellValues(player, playing);
		} catch (ScriptException e) {
			attack.start().fail(e);
		}
	}

	private static void stopCharging(Player player, State state) {
		if (state.charging == null) return;
		Playing playing = state.charging.playing;
		state.charging = null;
		if (playing != null && Animator.has(player, playing)) Animator.stopToOthers(player, playing.animation().id(), FADE);
	}

	private static void answer(Player player, State state) {
		if (state.startedAt == player.level().getGameTime()) return;
		Request request = state.waiting;
		Attack attack = request.attack;
		boolean onHit = attack.input().equals(Move.Trigger.HIT);
		// worked out again on every retry, the press packet can be late
		int held = request.press == null ? request.held : Math.min(request.held, ticksHeld(request.press) + slack(player));
		boolean may = able(player) && !prevented(player) && attack.fits(player) && attack.ready(onHit ? new SinceHit(state) : state);
		if (may && onHit) may = state.run().landedAt >= 0;
		if (may && (attack.input().equals(Move.Trigger.LAND) && !grounded(player) || !attack.canStart(player, held))) {
			// sprinting and on ground reach the server late
			if (player.level().getGameTime() < request.until) return;
			may = false;
		}
		state.waiting = null;
		if (may && start(player, state, attack, request.sequence, held)) state.startedAt = player.level().getGameTime();
		else deny(state, attack.id(), request.sequence);
	}

	// the client already stopped its old attack. not stop(), late hits still count
	private static void deny(State state, ResourceLocation attack, int sequence) {
		refuse(state, attack, sequence);
		if (state.running != null) cancel(state.player, state);
	}

	public static boolean play(Player player, Attack attack, boolean force) {
		State state = STATES.computeIfAbsent(player, State::new);
		if (state.starting || !able(player)) return false;
		if (!attack.fits(player) || !force && !attack.ready(state) || !attack.canStart(player, 0)) return false;
		Run replaced = state.running;
		int sequence = -(state.played + 1);
		if (!start(player, state, attack, sequence, 0)) return false;
		state.played++;
		refuseWaiting(state);
		if (state.running != null && state.running.sequence == sequence) {
			state.told = state.played;
			if (player instanceof ServerPlayer serverPlayer) PlatformHelper.getInstance().playAttack(serverPlayer, attack.id(), sequence);
			tellValues(player, state.running.playing);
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

	private static void refuseWaiting(State state) {
		if (state.waiting != null) refuse(state, state.waiting.attack.id(), state.waiting.sequence);
		state.waiting = null;
	}

	private static boolean start(Player player, State state, Attack attack, int sequence, int held) {
		state.starting = true;
		try {
			if (!PlatformHelper.getInstance().canStart(player, attack)) return false;
			stopCharging(player, state);
			if (state.running != null) end(player, state);
			Animator.dropEndedAttack(player);
			Run run = new Run(attack, sequence);
			state.running = run;
			state.ended = null;
			state.vanillaUntil = -1;
			player.resetAttackStrengthTicker();
			attack.start().run(player, attack.animation() == null ? null : run, held);
			if (state.running == run && run.playing == null) {
				close(player, state);
				// the play block failed here but not on the client, cancel it there
				if (attack.animation() != null) refuse(state, attack.id(), sequence);
			}
		} finally {
			state.starting = false;
		}
		return true;
	}

	public static void stop(Player player) {
		Animator.dropEndedAttack(player);
		State state = STATES.get(player);
		if (state == null) return;
		refuseWaiting(state);
		if (state.running != null) cancel(player, state);
	}

	// the client already stopped the row, so timing doesn't matter
	public static void stopRow(Player player, ResourceLocation id, int number, int index) {
		State state = STATES.get(player);
		if (state == null || !player.isAlive() || Scripts.current().animationStops().getOrDefault(id, List.of()).stream().noneMatch(row -> row.index() == index)) {
			return;
		}
		Request waiting = state.waiting;
		if (waiting != null && waiting.sequence == number) {
			Attack.Play play = waiting.attack.animation();
			if (play == null || !play.animation().equals(id)) return;
			state.waiting = null;
			if (state.running != null) end(player, state);
		} else if (state.running != null && state.running.sequence == number && state.running.playing.animation().id().equals(id)) {
			Playing playing = close(player, state).playing;
			// hits from before the stop can still arrive
			if (Animator.has(player, playing)) Animator.endToOthers(player, id, FADE);
		}
	}

	public static boolean playing(Player player, @Nullable ResourceLocation id) {
		State state = STATES.get(player);
		return state != null && state.running != null && (id == null || state.running.attack.id().equals(id));
	}

	public static boolean open(Player player, @Nullable String window) {
		State state = STATES.get(player);
		return state != null && state.open(window == null ? Attack.COMBO : window);
	}

	public static boolean ending(Player player) {
		State state = STATES.get(player);
		return state != null && state.running != null && state.running.playing != null && state.almostOver();
	}

	// get this before the hit, its triggers can start another attack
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

	public static boolean softLanding(Player player) {
		State state = STATES.get(player);
		if (state == null || state.running == null || state.running.playing == null) return false;
		Playing playing = state.running.playing;
		long now = player.level().getGameTime();
		var skips = Scripts.current().animationSkips().getOrDefault(playing.animation().id(), List.of());
		return AnimationSkip.landing(skips, playing, now - lateSlack(player, playing), now + slack(player));
	}

	public static void playOwn(Player player, Run run, Playing playing, Map<String, Object> values) {
		Playing own = Animator.workOut(player, playing, values);
		State state = STATES.get(player);
		// working out the values can have stopped the attack
		if (state.running != run) return;
		run.playing = own;
		Animator.playToOthers(player, own, values, run.attack);
		if (state.running == run && -run.sequence <= state.told) tellValues(player, own);
	}

	private static void tellValues(Player player, Playing playing) {
		if (player instanceof ServerPlayer serverPlayer && (playing.rows() != null || !playing.values().isEmpty())) {
			PlatformHelper.getInstance().attackValues(serverPlayer, playing);
		}
	}

	public static void jumped(Player player, Playing from, Playing to) {
		State state = STATES.get(player);
		if (state == null) return;
		if (state.running != null && state.running.playing == from) state.running.playing = to;
		if (state.charging != null && state.charging.playing == from) state.charging.playing = to;
	}

	public static void tick(Player player) {
		// here since a thrown weapon can be in a chunk that doesn't tick
		ThrownRow.out(player);
		State state = STATES.get(player);
		if (state == null) return;
		if (state.running != null) check(player, state);
		if (state.waiting != null) answer(player, state);
		charge(player, state);
		noteVanilla(player, state);
	}

	private static void check(Player player, State state) {
		Playing playing = state.running.playing;
		Animation animation = playing.animation();
		if (!player.isAlive() || !Animator.has(player, playing)) {
			end(player, state);
		} else if (!state.running.attack.fits(player)) {
			cancel(player, state);
		} else if (player.level().getGameTime() >= playing.ends()
			|| animation.loop() != Animation.Loop.LOOP && Animator.seconds(playing, player.level().getGameTime()) >= animation.length()) {
			state.ended = close(player, state);
			// nothing else would ever end a HOLD animation
			if (animation.loop() == Animation.Loop.HOLD && player.level().getGameTime() < playing.ends()) Animator.endToOthers(player, animation.id(), playing.fadeOut());
			else Animator.end(player, playing);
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
		if (playing != null && Animator.has(player, playing)) Animator.stopToOthers(player, playing.animation().id(), FADE);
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
			refuseWaiting(state);
			if (state.running != null) cancel(player, state);
			state.ended = null;
			Animator.dropEndedAttack(player);
		});
	}

	public static void forget(Player player) {
		State state = STATES.remove(player);
		if (state == null) return;
		// leaving mid attack still costs the cooldown
		if (state.running != null) close(state.player, state);
		long now = player.level().getGameTime();
		COOLDOWNS.put(player.getUUID(), state.ready);
		COOLDOWNS.values().removeIf(ready -> {
			ready.values().removeIf(at -> at <= now);
			return ready.isEmpty();
		});
	}

	public static void resetCooldowns(Player player) {
		COOLDOWNS.remove(player.getUUID());
	}

	public static void clearCooldowns() {
		COOLDOWNS.clear();
	}

	private PlayerAttacks() {
	}
}
