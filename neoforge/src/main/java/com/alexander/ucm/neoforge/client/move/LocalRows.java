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
	// wait for tick(), movement outside of it gets lost
	private static final List<Jump> JUMPS = new ArrayList<>();
	// 8 degrees, like vanilla
	private static final double BRUSHING = Math.cos(Math.toRadians(8));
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

	private record Jump(ResourceLocation animation, int number, double target, int asked, boolean refused) {
	}

	// where a skip left off, for when the server refuses it
	private record Left(@Nullable Refused row, double target, double reached, double checked, Set<LocalRowHits.Struck> struck) {
		private Left after(double seconds) {
			return new Left(row, target, Math.max(reached, seconds), Math.max(checked, seconds), struck);
		}
	}

	private record Refused(int row, long pass) {
	}

	private record Started(Move.Movement movement, float heading) {
	}

	private static final class Run {
		private Playing playing;
		private double reached = -1;
		private double checked = -1;
		@Nullable
		private Where row;
		@Nullable
		private Pass hit;
		private Move.Aimed aimed;
		private float yaw;
		private float pitch;
		private boolean floats;
		private final Map<LocalRowHits.Struck, IntSet> struck = new HashMap<>();
		private final RowCarry carry = new RowCarry();
		private final List<Pass> moved = new ArrayList<>();
		private boolean over;
		private boolean answered;
		private int asked;
		@Nullable
		private Left left;
		private final Set<Refused> refused = new HashSet<>();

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
			JUMPS.clear();
			out = following = false;
			return;
		}
		if (mc.isPaused()) return;
		long now = player.level().getGameTime();
		boolean stunned = Hits.stunned(player);
		boolean walled = walled(player);
		settle(player);
		if (stunned) STARTED.clear();
		else start(player);
		out = locked = floats = false;
		way = Vec3.ZERO;
		for (Jump jump : JUMPS) jump(player, jump, now, stunned);
		JUMPS.clear();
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
				if (skip(player, run, now, walled)) {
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

	private static boolean skip(LocalPlayer player, Run run, long now, boolean walled) {
		Playing playing = run.playing;
		if (now >= playing.ends()) return false;
		Animation animation = playing.animation();
		double at = seconds(playing, now);
		Pass pass = Pass.between(animation, at, at).getFirst();
		// a landing skip would never happen while flying
		if (playing.move() && player.getAbilities().flying && ClientAnimations.skips(animation.id()).stream().anyMatch(skip -> skip.when() == AnimationSkip.When.LAND && skip.holds(pass))) {
			player.getAbilities().flying = false;
			player.onUpdateAbilities();
		}
		AnimationSkip row = due(player, run, pass, walled);
		if (row == null) return false;
		double before = row.before(animation, pass), target = row.target(animation, pass);
		double reached = Math.max(run.reached, before), checked = Math.max(run.checked, before);
		jump(player, run, now, before, target, false);
		// a hit needs another one anyway
		Refused again = row.when() == AnimationSkip.When.HIT ? null : new Refused(row.index(), pass.index());
		run.left = new Left(again, target, reached, checked, Set.copyOf(run.struck.keySet()));
		run.asked++;
		PacketDistributor.sendToServer(new AnimationSkipRowPayload(animation.id(), playing.number(), row.index()));
		return true;
	}

	// the server jumped first, for a condition of the pack or a thrown weapon that hit, or it refused our skip
	public static void jump(ResourceLocation id, int number, double target, int asked, boolean refused) {
		JUMPS.add(new Jump(id, number, target, asked, refused));
	}

	private static void jump(LocalPlayer player, Jump jump, long now, boolean stunned) {
		ResourceLocation id = jump.animation;
		int number = jump.number;
		List<Playing> list = ClientAnimations.playing(player.getId(), now);
		if (list == null) return;
		for (Playing playing : List.copyOf(list)) {
			if (playing.number() != number || !playing.animation().id().equals(id) || playing.stoppedAt() != Double.POSITIVE_INFINITY || ranOut(playing, now)) continue;
			Run run = RUNS.remove(new Key(id, playing.start(), number));
			if (run == null) run = new Run();
			run.playing = playing;
			// it still has to answer our last skip, that puts us right
			if (jump.asked >= run.asked) {
				if (jump.refused) back(player, run, now, jump.target);
				else jump(player, run, now, ClientAnimations.beforeSkip(playing, jump.target), jump.target, stunned);
			} else if (!jump.refused && run.left != null) {
				run.left = run.left.after(jump.target - Animator.JUST_BEFORE);
			}
			RUNS.put(new Key(id, run.playing.start(), number), run);
			return;
		}
	}

	private static void back(LocalPlayer player, Run run, long now, double target) {
		Playing playing = run.playing;
		Left left = run.left;
		double just = target - Animator.JUST_BEFORE;
		if (left != null && left.row != null) run.refused.add(left.row);
		if (left != null && target < left.target) {
			// what we played after the skip didn't count
			run.reached = Math.min(left.reached, just);
			run.checked = Math.min(left.checked, just);
			run.struck.keySet().retainAll(left.struck);
		} else {
			run.reached = Math.max(run.reached, just);
			run.checked = Math.max(run.checked, just);
		}
		run.left = null;
		run.hit = null;
		ClientAnimations.back(now, player.getId(), playing.animation().id(), playing.number(), target, run.reached);
		run.playing = playing.jump(now, target);
		LocalAttacks.jumped(run.playing);
	}

	private static void jump(LocalPlayer player, Run run, long now, double before, double target, boolean stunned) {
		Playing playing = run.playing;
		Animation animation = playing.animation();
		if (run.checked < before) {
			List<Pass> passes = Pass.between(animation, run.checked, before);
			LocalRowHits.release(player, playing, passes);
			// report before the jump, the server checks against where it is when the hits arrive
			LocalRowHits.check(player, playing, passes, run.struck);
		}
		if (run.reached < before) move(player, run, before, stunned);
		ClientAnimations.jump(now, player.getId(), animation.id(), playing.number(), target);
		run.playing = playing.jump(now, target);
		// a late one can find us past it
		run.reached = Math.max(run.reached, target - Animator.JUST_BEFORE);
		run.checked = Math.max(run.checked, target - Animator.JUST_BEFORE);
		run.hit = null;
		LocalAttacks.jumped(run.playing);
	}

	@Nullable
	private static AnimationSkip due(LocalPlayer player, Run run, Pass pass, boolean walled) {
		if (Hits.stunned(player)) return null;
		Animation animation = run.playing.animation();
		for (AnimationSkip row : ClientAnimations.skips(animation.id())) {
			if (run.refused.contains(new Refused(row.index(), pass.index()))) continue;
			// the clock can go backwards into a row we already left
			if (row.holds(pass) && run.checked < row.target(animation, pass) - Animator.JUST_BEFORE && triggered(player, run, row, pass, walled)) return row;
		}
		return null;
	}

	private static boolean triggered(LocalPlayer player, Run run, AnimationSkip row, Pass pass, boolean walled) {
		return switch (row.when()) {
			case LAND -> player.onGround() || player.isInLiquid();
			case HIT -> run.hit != null && run.hit.index() == pass.index() && row.holds(run.hit);
			case WALL -> walled;
			case RELEASE -> !LocalAttacks.holdsButton(run.playing);
			case BLOCK -> false;
		};
	}

	// vanilla only knows minor ones while a movement key is held, a row moves without
	private static boolean walled(LocalPlayer player) {
		if (!player.horizontalCollision || player.minorHorizontalCollision) return false;
		Vec3 wanted = way.multiply(1, 0, 1), moved = player.position().subtract(player.xo, player.yo, player.zo).multiply(1, 0, 1);
		return !following || wanted.lengthSqr() < 1e-5 || moved.lengthSqr() < 1e-5 || wanted.normalize().dot(moved.normalize()) < BRUSHING;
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
		AnimationSkip row = due(player, run, pass, walled(player));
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
		Pass hit = LocalRowHits.check(player, playing, playing.passes(from, run.checked), run.struck);
		if (hit != null) run.hit = hit;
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
