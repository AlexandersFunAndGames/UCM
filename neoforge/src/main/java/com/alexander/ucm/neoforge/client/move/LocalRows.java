package com.alexander.ucm.neoforge.client.move;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationCarry;
import com.alexander.ucm.anim.AnimationMovement;
import com.alexander.ucm.anim.AnimationSkip;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.Pass;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.anim.RowCarry;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.neoforge.AnimationSkipRowPayload;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.script.Where;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class LocalRows {
	private static final Map<Key, Run> RUNS = new HashMap<>();
	// rows that just started, their reset and impulse go in after this tick's movement
	private static final List<Started> STARTED = new ArrayList<>();
	static boolean out;
	static boolean following;
	static boolean locked;
	static float input;
	static float yaw;
	static float pitch;
	private static boolean floats;
	private static Vec3 way = Vec3.ZERO;

	// a freeze or stop makes a new Playing with the same key, a jump moves the run to a new key
	private record Key(ResourceLocation animation, long start, int number) {
	}

	private record Started(Move.Movement movement, float heading) {
	}

	private static final class Run {
		private Playing playing;
		private double reached = -1;
		private double checked = -1;
		@Nullable
		private Where row;
		private Move.Aimed aimed;
		private float yaw;
		private float pitch;
		private boolean floats;
		private final Map<LocalRowHits.Struck, IntSet> struck = new HashMap<>();
		private final RowCarry carry = new RowCarry();
		private final List<Pass> moved = new ArrayList<>();
		private boolean over;
		private boolean answered;

		private List<AnimationCarry> carries() {
			return ClientAnimations.carries(playing.animation().id());
		}

		private Pass pass() {
			return Pass.between(playing.animation(), reached, reached).getFirst();
		}
	}

	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || !player.isAlive()) {
			RUNS.values().forEach(run -> run.carry.clear());
			RUNS.clear();
			STARTED.clear();
			out = following = false;
			return;
		}
		if (mc.isPaused()) return;
		long now = player.level().getGameTime();
		boolean stunned = Hits.stunned(player);
		settle(player);
		if (stunned) STARTED.clear();
		else start(player);
		out = locked = floats = false;
		way = Vec3.ZERO;
		Set<Key> live = new HashSet<>();
		List<Playing> list = ClientAnimations.playing(player.getId(), now);
		if (list != null) {
			// skip() changes the list
			for (Playing playing : List.copyOf(list)) {
				ResourceLocation id = playing.animation().id();
				if (playing.stoppedAt() != Double.POSITIVE_INFINITY || !ClientAnimations.waits(playing) && ClientAnimations.movements(playing).isEmpty()
					&& ClientAnimations.hitboxes(playing).isEmpty() && ClientAnimations.skips(id).isEmpty()) continue;
				Key key = new Key(id, playing.start(), playing.number());
				Run run = RUNS.computeIfAbsent(key, k -> new Run());
				run.answered = run.playing != null && run.playing.rows() != playing.rows();
				run.playing = playing;
				if (skip(player, run, now)) {
					RUNS.remove(key);
					key = new Key(id, run.playing.start(), playing.number());
					RUNS.put(key, run);
				}
				live.add(key);
			}
		}
		var runs = RUNS.entrySet().iterator();
		while (runs.hasNext()) {
			var entry = runs.next();
			Run run = entry.getValue();
			boolean gone = !live.contains(entry.getKey());
			boolean over = gone && ranOut(run.playing, now);
			if (!gone || over) advance(player, run, now, stunned);
			run.over = over;
			if (!gone || over) continue;
			run.carry.clear();
			runs.remove();
		}
		if (following) LocalMoves.go(player, way, floats);
		else start(player);
	}

	public static void carry(int sequence, int target) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (!(player.level().getEntity(target) instanceof LivingEntity taken)) return;
		for (Run run : RUNS.values()) {
			if (run.playing.number() == sequence) run.carry.add(player, taken, run.carries(), run.pass());
		}
	}

	public static void carryAlong() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.isPaused()) return;
		RUNS.values().removeIf(run -> {
			for (Pass pass : run.moved) run.carry.tick(mc.player, run.carries(), pass);
			// nothing moves anymore once the duration is over
			if (run.over || run.moved.isEmpty()) run.carry.clear();
			run.moved.clear();
			return run.over;
		});
	}

	private static boolean skip(LocalPlayer player, Run run, long now) {
		Playing playing = run.playing;
		if (now >= playing.ends()) return false;
		Animation animation = playing.animation();
		double at = seconds(playing, now);
		Pass pass = Pass.between(animation, at, at).getFirst();
		// a landing skip would never happen while flying
		if (playing.move() && player.getAbilities().flying && ClientAnimations.skips(animation.id()).stream().anyMatch(skip -> skip.holds(pass))) {
			player.getAbilities().flying = false;
			player.onUpdateAbilities();
		}
		AnimationSkip row = due(player, run, pass);
		if (row == null) return false;
		double before = row.before(animation, pass), target = row.target(animation, pass);
		if (run.checked < before) {
			List<Pass> passes = Pass.between(animation, run.checked, before);
			LocalRowHits.release(player, playing, passes);
			// report before the jump, the server checks against where it is when the hits arrive
			LocalRowHits.check(player, playing, passes, run.struck);
		}
		if (run.reached < before) move(player, run, before, false);
		ClientAnimations.jump(now, player.getId(), animation.id(), playing.number(), target);
		run.playing = playing.jump(now, target);
		run.reached = run.checked = target - Animator.JUST_BEFORE;
		LocalAttacks.jumped(run.playing);
		PacketDistributor.sendToServer(new AnimationSkipRowPayload(animation.id(), playing.number(), row.index()));
		return true;
	}

	@Nullable
	private static AnimationSkip due(LocalPlayer player, Run run, Pass pass) {
		if (!player.onGround() && !player.isInLiquid() || Hits.stunned(player)) return null;
		Animation animation = run.playing.animation();
		for (AnimationSkip row : ClientAnimations.skips(animation.id())) {
			// the clock can go backwards into a row we already left
			if (row.holds(pass) && run.checked < row.target(animation, pass) - Animator.JUST_BEFORE) return row;
		}
		return null;
	}

	// LocalAttacks calls this before it looks at the hand, tick() runs too late
	static void release(LocalPlayer player, Playing playing) {
		long now = player.level().getGameTime();
		for (Run run : RUNS.values()) {
			if (run.playing.move() && run.playing.number() == playing.number()
				&& run.playing.animation().id().equals(playing.animation().id())) release(player, run, now);
		}
	}

	private static void release(LocalPlayer player, Run run, long now) {
		Animation animation = run.playing.animation();
		double to = seconds(run.playing, now);
		Pass pass = Pass.between(animation, to, to).getFirst();
		AnimationSkip row = due(player, run, pass);
		if (row != null) to = row.before(animation, pass);
		LocalRowHits.release(player, run.playing, run.playing.passes(run.checked, to));
	}

	// run before new rows start, or it wipes their impulse
	private static void settle(LocalPlayer player) {
		// a stun keeps the velocity, the knockback is in it
		if (following && !Hits.stunned(player)) LocalMoves.settle(player, floats);
		following = false;
	}

	private static void start(LocalPlayer player) {
		for (Started row : STARTED) LocalMoves.start(player, row.movement, row.heading);
		STARTED.clear();
	}

	private static boolean ranOut(Playing playing, long now) {
		return now >= playing.ends() || playing.animation().loop() != Animation.Loop.LOOP && playing.seconds(now) >= playing.animation().length();
	}

	static void report(LocalPlayer player, @Nullable ResourceLocation animation) {
		long now = player.level().getGameTime();
		for (Run run : RUNS.values()) {
			Playing playing = run.playing;
			if (!playing.move() || !playing.animation().id().equals(animation)) continue;
			hits(player, run, now);
		}
	}

	// hits ignore freezes since the server doesn't know about them, rows would arrive too late
	private static void hits(LocalPlayer player, Run run, long now) {
		Playing playing = run.playing;
		double from = run.checked;
		if (from >= playing.endSeconds()) return;
		release(player, run, now);
		run.checked = Math.max(from, seconds(playing, now));
		LocalRowHits.check(player, playing, playing.passes(from, run.checked), run.struck);
	}

	private static double seconds(Playing playing, double time) {
		return (time - playing.start()) * playing.speed() / 20 + 1e-4;
	}

	private static void advance(LocalPlayer player, Run run, long now, boolean stunned) {
		hits(player, run, now);
		// the clock can go back a tick
		move(player, run, Math.max(run.reached, seconds(run.playing, run.playing.shown(now))), stunned);
	}

	private static void move(LocalPlayer player, Run run, double to, boolean stunned) {
		double from = run.reached;
		if (from >= run.playing.endSeconds()) return;
		run.reached = to;
		List<Pass> passes = run.playing.passes(from, to);
		run.moved.addAll(passes);
		for (Pass pass : passes) {
			for (AnimationMovement row : ClientAnimations.movements(run.playing)) {
				if (pass.to() < row.from() || pass.from() >= row.to()) continue;
				Move.Movement movement = row.movement();
				boolean starts = pass.from() < row.from() || run.answered && !row.where().equals(run.row);
				// a reload can bring in a row that's already halfway through
				if (starts || !row.where().equals(run.row)) {
					run.row = row.where();
					LivingEntity target = movement.aim() == null ? null : Hits.aimTarget(player, movement.aim());
					run.aimed = movement.aimed(player.getBoundingBox(), target == null ? null : target.getBoundingBox(),
						LocalMoves.heading(player, movement));
					run.floats = movement.floats(player.onGround());
					run.yaw = player.getYRot();
					run.pitch = player.getXRot();
					if (starts && !stunned) STARTED.add(new Started(movement, run.aimed.heading()));
				}
				input = out ? Math.min(input, movement.input()) : movement.input();
				out = true;
				if (!movement.turn()) {
					locked = true;
					yaw = run.yaw;
					pitch = run.pitch;
				}
				float since = row.progress(pass.from());
				if (stunned || !movement.moves(since) || player.isPassenger()) continue;
				way = way.add(run.aimed.turned(movement.at(row.progress(pass.to())).subtract(movement.at(since))));
				floats |= run.floats;
				following = true;
			}
		}
	}

	private LocalRows() {
	}
}
