package com.alexander.ucm.editor.anim;

import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Weapon;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public record Flight(List<Vec3> spots, List<Vec3> taken, int[] starts, double[] launches) {
	private static final int RISING = 3, FALLING = 8;
	private static final double JUMP = 0.42, STANDING = -0.0784, AIR = 0.91, GROUND = 0.546;
	private static final Vec3 ENEMY = new Vec3(1.8, 0, 0), HELD = new Vec3(1.2, 0, 0);

	public static int jump(ResourceLocation id, Collection<Weapon> weapons) {
		boolean rising = false, falling = false;
		for (Weapon weapon : weapons) {
			boolean air = weapon.air().stream().anyMatch(move -> move.id().equals(id));
			rising |= weapon.jump().stream().anyMatch(move -> move.id().equals(id)) || air && weapon.jump().isEmpty();
			falling |= air;
		}
		return rising ? RISING : falling ? FALLING : 0;
	}

	public static Flight of(Move move, double attackSpeed, int jump) {
		int[] ticks = move.durations(attackSpeed), starts = new int[ticks.length + 1];
		double[] launches = new double[ticks.length];
		Walk walk = new Walk();
		if (jump > 0) walk.speed = new Vec3(0, JUMP, 0);
		for (int i = 0; i < jump; i++) walk.step(false);
		boolean hit = false;
		for (int i = 0; i < ticks.length; i++) {
			Move.Phase phase = move.phases().get(i);
			starts[i] = walk.spots.size() - 1;
			Move.Movement movement = phase.movement();
			if (walk.following) walk.settle();
			if (movement != null) walk.speed = (movement.reset() ? Vec3.ZERO : walk.speed).add(movement.impulse());
			launches[i] = walk.speed.y;
			hit |= !phase.hits().isEmpty();
			boolean floats = movement != null && movement.floats(walk.at().y == 0);
			for (int tick = 0; tick < ticks[i]; tick++) {
				float progress = (float) tick / ticks[i];
				if (movement != null && movement.moves(progress)) walk.follow(movement.at((float) (tick + 1) / ticks[i]).subtract(movement.at(progress)), floats);
				else if (walk.following) walk.settle();
				walk.step(hit && phase.carry());
				if (phase.land() && walk.at().y == 0) break;
			}
		}
		starts[ticks.length] = walk.spots.size() - 1;
		return new Flight(walk.spots, walk.taken, starts, launches);
	}

	private static final class Walk {
		private final List<Vec3> spots = new ArrayList<>(List.of(Vec3.ZERO)), taken = new ArrayList<>(List.of(ENEMY));
		private Vec3 speed = new Vec3(0, STANDING, 0);
		private double falling;
		private boolean following, floating;

		private Vec3 at() {
			return spots.getLast();
		}

		private void follow(Vec3 step, boolean floats) {
			speed = floats ? step : step.with(Direction.Axis.Y, speed.y);
			following = true;
			floating = floats;
		}

		private void settle() {
			speed = new Vec3(0, floating ? 0 : speed.y, 0);
			following = false;
		}

		private void step(boolean held) {
			Vec3 from = at(), to = from.add(speed);
			double drag = from.y == 0 ? GROUND : AIR;
			if (to.y <= 0) {
				to = to.with(Direction.Axis.Y, 0);
				speed = speed.with(Direction.Axis.Y, 0);
			}
			speed = new Vec3(speed.x * drag, (speed.y - 0.08) * 0.98, speed.z * drag);
			Vec3 enemy = taken.getLast();
			if (held) {
				falling = 0;
				enemy = to.add(enemy.subtract(from).lerp(HELD, 0.4));
			} else {
				falling = (falling - 0.08) * 0.98;
				enemy = enemy.add(0, falling, 0);
			}
			spots.add(to);
			taken.add(new Vec3(enemy.x, Math.max(0, enemy.y), enemy.z));
		}
	}

	public int end() {
		return starts[starts.length - 1];
	}

	public int phase(float tick) {
		int phase = starts.length - 2;
		while (phase >= 0 && starts[phase] > tick + 0.001F) phase--;
		return phase;
	}

	public Vec3 spot(float tick) {
		return between(spots, tick);
	}

	public Vec3 enemy(float tick) {
		return between(taken, tick);
	}

	private static Vec3 between(List<Vec3> list, float tick) {
		int from = Mth.clamp((int) tick, 0, list.size() - 1);
		return list.get(from).lerp(list.get(Math.min(from + 1, list.size() - 1)), Mth.clamp(tick - from, 0, 1));
	}

	public List<Integer> corners(int phase) {
		List<Integer> corners = new ArrayList<>();
		bend(starts[phase], starts[phase + 1], starts[phase], corners);
		if (starts[phase + 1] > starts[phase]) corners.add(starts[phase + 1] - starts[phase]);
		return corners;
	}

	private void bend(int from, int to, int start, List<Integer> corners) {
		int worst = -1;
		double most = 0.15;
		for (int tick = from + 1; tick < to; tick++) {
			double off = spots.get(tick).distanceTo(spots.get(from).lerp(spots.get(to), (double) (tick - from) / (to - from)));
			if (off <= most) continue;
			most = off;
			worst = tick;
		}
		if (worst < 0) return;
		bend(from, worst, start, corners);
		corners.add(worst - start);
		bend(worst, to, start, corners);
	}

	public double peak() {
		return spots.stream().mapToDouble(Vec3::y).max().orElseThrow();
	}

	public Vec3 push(int phase, Vec3 end) {
		Vec3 start = spots.get(starts[phase]), now = spots.get(starts[phase + 1]);
		double height = Math.max(0, end.y);
		boolean lifts = height > 0.05;
		double flat = 0, up = 0, fallen = 0, flatPart = 1, upPart = 1, falling = 0;
		for (int tick = starts[phase]; tick < starts[phase + 1]; tick++) {
			flat += flatPart;
			up += upPart;
			fallen += falling;
			boolean grounded = spots.get(tick).y == 0 && (tick == starts[phase] || !lifts);
			flatPart *= grounded ? GROUND : AIR;
			upPart *= 0.98;
			falling = (falling + 0.08) * 0.98;
		}
		double free = start.y + launches[phase] * up - fallen;
		return new Vec3((end.x - now.x) / flat, now.y == 0 && !lifts ? 0 : (height - free) / up, (end.z - now.z) / flat);
	}
}
