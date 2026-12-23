package com.alexander.ucm.neoforge.client.move;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationMovement;
import com.alexander.ucm.anim.Pass;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.script.Where;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class LocalRows {
	private static final Map<Key, Run> RUNS = new HashMap<>();
	private static final List<Started> STARTED = new ArrayList<>();
	static boolean out;
	static boolean following;
	static boolean locked;
	static float input;
	static float yaw;
	static float pitch;
	private static boolean floats;
	private static Vec3 way = Vec3.ZERO;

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
		private float heading;
		private float yaw;
		private float pitch;
		private boolean floats;
		private final Map<LocalRowHits.Struck, IntSet> struck = new HashMap<>();
	}

	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || !player.isAlive()) {
			RUNS.clear();
			STARTED.clear();
			out = following = false;
			return;
		}
		if (mc.isPaused()) return;
		long now = player.level().getGameTime();
		Set<Key> there = new HashSet<>();
		List<Playing> list = ClientAnimations.playing(player.getId(), now);
		if (list != null) {
			for (Playing playing : list) {
				ResourceLocation id = playing.animation().id();
				if (playing.stoppedAt() != Double.POSITIVE_INFINITY || ClientAnimations.movements(id).isEmpty() && ClientAnimations.hitboxes(id).isEmpty()) continue;
				Key key = new Key(id, playing.start(), playing.number());
				there.add(key);
				RUNS.computeIfAbsent(key, k -> new Run()).playing = playing;
			}
		}
		settle(player);
		boolean stunned = Hits.stunned(player);
		if (stunned) STARTED.clear();
		else start(player);
		out = locked = floats = false;
		way = Vec3.ZERO;
		var runs = RUNS.entrySet().iterator();
		while (runs.hasNext()) {
			var entry = runs.next();
			Run run = entry.getValue();
			boolean gone = !there.contains(entry.getKey());
			if (!gone || ranOut(run.playing, now)) advance(player, run, now, stunned);
			if (gone) runs.remove();
		}
		if (following) LocalMoves.go(player, way, floats);
		else if (!LocalMoves.following()) start(player);
	}

	static void settle(LocalPlayer player) {
		if (following && !LocalMoves.following() && !Hits.stunned(player)) LocalMoves.settle(player, floats);
		following = false;
	}

	private static void start(LocalPlayer player) {
		for (Started row : STARTED) LocalMoves.start(player, row.movement, row.heading);
		STARTED.clear();
	}

	private static boolean ranOut(Playing playing, long now) {
		return playing.animation().loop() != Animation.Loop.LOOP && playing.seconds(now) >= playing.animation().length();
	}

	static void report(LocalPlayer player, @Nullable ResourceLocation animation) {
		long now = player.level().getGameTime();
		for (Run run : RUNS.values()) {
			Playing playing = run.playing;
			if (!playing.move() || !playing.animation().id().equals(animation)) continue;
			hits(player, run, now);
		}
	}

	private static void hits(LocalPlayer player, Run run, long now) {
		Playing playing = run.playing;
		double from = run.checked;
		run.checked = Math.max(from, seconds(playing, now));
		LocalRowHits.check(player, playing, Pass.between(playing.animation(), from, run.checked), run.struck);
	}

	private static double seconds(Playing playing, double time) {
		return (time - playing.start()) * playing.speed() / 20 + 1e-4;
	}

	private static void advance(LocalPlayer player, Run run, long now, boolean stunned) {
		Playing playing = run.playing;
		hits(player, run, now);
		double from = run.reached;
		run.reached = Math.max(from, seconds(playing, playing.shown(now)));
		for (Pass pass : Pass.between(playing.animation(), from, run.reached)) {
			for (AnimationMovement row : ClientAnimations.movements(playing.animation().id())) {
				if (pass.to() < row.from() || pass.from() >= row.to()) continue;
				Move.Movement movement = row.movement();
				boolean starts = pass.from() < row.from();
				if (starts || !row.where().equals(run.row)) {
					run.row = row.where();
					run.heading = LocalMoves.heading(player, movement);
					run.floats = movement.floats(player.onGround());
					run.yaw = player.getYRot();
					run.pitch = player.getXRot();
					if (starts && !stunned) STARTED.add(new Started(movement, run.heading));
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
				way = way.add(Move.Movement.turned(movement.at(row.progress(pass.to())).subtract(movement.at(since)), run.heading));
				floats |= run.floats;
				following = true;
			}
		}
	}

	private LocalRows() {
	}
}
