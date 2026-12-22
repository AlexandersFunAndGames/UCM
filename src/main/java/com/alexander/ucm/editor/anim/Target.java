package com.alexander.ucm.editor.anim;

import com.alexander.ucm.move.Blade;
import com.alexander.ucm.move.Carry;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

public record Target(List<Vec3> spots, List<Taken> taken, float turns) {
	private static final int RED = 10;
	private static final int STEPS = 8;
	private static final double KNOCKBACK = 0.4;

	public record Taken(float at, float damage, int hitstun, boolean flinch) {
	}

	public record Run(Move move, int first, int[] starts, int[] durations, List<Vec3> spots) {
		public static Run whole(Move move, Flight flight, double attackSpeed) {
			return new Run(move, 0, flight.starts(), move.durations(attackSpeed), flight.spots());
		}

		private int end() {
			return starts[starts.length - 1];
		}

		private int start(int phase) {
			return starts[phase - first];
		}

		private int phase(int tick) {
			int at = starts.length - 2;
			while (at >= 0 && starts[at] > tick) at--;
			return at < 0 ? -1 : first + at;
		}

		private Vec3 spot(int tick) {
			Vec3 spot = spots.get(Math.min(tick, spots.size() - 1));
			return new Vec3(-spot.z, spot.y, spot.x);
		}
	}

	public interface Swing {
		List<Blade> over(Move.Hit hit, int phase, int tick);
	}

	public record Thrown(Move.Hit hit, float leaves, Vec3 eyes, Function<Float, Vec3> chest) {
		public float turns() {
			return leaves + hit.area().range() / hit.thrown().speed();
		}

		@Nullable
		public Vec3 at(float tick, float turns) {
			if (tick < leaves) return null;
			float speed = hit.thrown().speed();
			Vec3 out = eyes.add(0, 0, (Math.min(tick, turns) - leaves) * speed);
			if (tick <= turns) return out;
			Vec3 back = chest.apply(tick);
			double left = out.distanceTo(back) - (tick - turns) * speed;
			return hit.thrown().returns() && left > 0 ? back.lerp(out, left / out.distanceTo(back)) : null;
		}
	}

	public static Target of(Run run, EntityDimensions you, EntityDimensions them, double away, Swing swing, ToDoubleFunction<Move.Hit> reach, ToDoubleFunction<Move.Hit> damage, @Nullable Thrown thrown) {
		Fight fight = new Fight(run, you, them, swing, reach, damage, thrown);
		fight.spots.add(new Vec3(0, 0, (you.width() + them.width()) / 2 + away));
		for (int tick = 0; tick < run.end() || fight.flying(tick); tick++) fight.tick(tick);
		return new Target(fight.spots, fight.taken, fight.turns);
	}

	private static final class Fight {
		private final Run run;
		private final EntityDimensions you, them;
		private final Swing swing;
		private final ToDoubleFunction<Move.Hit> reach, damage;
		@Nullable
		private final Thrown thrown;
		private final List<Vec3> spots = new ArrayList<>();
		private final List<Taken> taken = new ArrayList<>();
		private final IntSet rounds = new IntOpenHashSet();
		private Vec3 speed = new Vec3(0, Flight.STANDING, 0);
		private boolean carried;
		private float hurt;
		private int safe;
		private float turns;

		private Fight(Run run, EntityDimensions you, EntityDimensions them, Swing swing, ToDoubleFunction<Move.Hit> reach, ToDoubleFunction<Move.Hit> damage, @Nullable Thrown thrown) {
			this.run = run;
			this.you = you;
			this.them = them;
			this.swing = swing;
			this.reach = reach;
			this.damage = damage;
			this.thrown = thrown;
			if (thrown != null) turns = thrown.turns();
		}

		private boolean flying(int tick) {
			return thrown != null && (tick < thrown.leaves || thrown.at(tick, turns) != null);
		}

		private void tick(int tick) {
			int phase = run.phase(tick);
			Vec3 me = run.spot(tick), from = spots.getLast(), to;
			boolean over = tick >= run.end();
			if (carried && !over && run.move.phases().get(phase).carry()) {
				Vec3 held = new Vec3(0, 0, (you.width() + them.width()) / 2 + Carry.GAP);
				to = Flight.moved(run.spot(tick + 1), from.subtract(me).lerp(held, Carry.PULL));
				speed = Vec3.ZERO;
			} else {
				to = Flight.moved(from, speed);
				speed = Flight.slowed(speed, from, to);
			}
			AABB box = them.makeBoundingBox(from);
			if (phase >= 0 && !over) strike(tick, phase, me, box, to.y == 0);
			if (thrown != null) fly(tick, phase, me, box, to.y == 0);
			spots.add(to);
		}

		private void strike(int tick, int phase, Vec3 me, AABB box, boolean grounded) {
			int round = run.move.round(phase);
			if (rounds.contains(round)) return;
			for (Move.Hit hit : run.move.phases().get(phase).hits()) {
				if (hit.thrown() != null) continue;
				float into = hit.area().shape() == Move.Shape.BLADE ? cut(hit, tick, phase, me, box) : touched(hit, tick, phase, me, box);
				if (into < 0) continue;
				rounds.add(round);
				take(hit, tick, into, phase, box.getCenter().subtract(me), grounded);
				return;
			}
		}

		private float cut(Move.Hit hit, int tick, int phase, Vec3 me, AABB box) {
			Vec3 eye = me.add(0, you.eyeHeight(), 0);
			double far = reach.applyAsDouble(hit);
			if (!hit.active(progress(tick, phase), progress(tick + 1, phase)) || !Hits.along(eye, hit, far, box, 0)) return -1;
			int started = run.move.swing(phase);
			List<Blade> blades = swing.over(hit, started, tick - run.start(started));
			for (int i = 1; i <= blades.size(); i++) {
				if (!Hits.struck(eye, 0, 0, blades.subList(0, i), far, List.of(box), Function.identity()).isEmpty()) return (i - 1F) / (blades.size() - 1);
			}
			return -1;
		}

		private float touched(Move.Hit hit, int tick, int phase, Vec3 me, AABB box) {
			Vec3 eye = me.add(0, you.eyeHeight(), 0);
			AABB self = you.makeBoundingBox(me);
			float since = Math.max(progress(tick, phase), hit.after());
			for (int i = 0; i <= STEPS; i++) {
				float into = (float) i / STEPS, until = Math.min(progress(tick + into, phase), hit.before());
				if (until >= since && hit.path(since, until).stream().anyMatch(area -> Hits.inside(area, eye, 0, self, box))) return into;
			}
			return -1;
		}

		private float progress(float tick, int phase) {
			return (tick - run.start(phase)) / run.durations[phase];
		}

		private void fly(int tick, int phase, Vec3 me, AABB box, boolean grounded) {
			for (int i = 0; i < STEPS; i++) {
				float into = (float) i / STEPS, at = tick + into, next = at + 1F / STEPS;
				boolean out = at < turns;
				Vec3 from = thrown.at(at, turns), to = thrown.at(out ? Math.min(next, turns) : next, turns);
				int round = out ? -1 : -2;
				if (from == null || to == null || rounds.contains(round)) continue;
				Vec3 touch = Hits.touch(box, thrown.hit.thrown().width(), from, to);
				if (touch == null) continue;
				rounds.add(round);
				if (out && thrown.hit.thrown().pierce() == 1) turns = at + (float) touch.distanceTo(from) / thrown.hit.thrown().speed();
				Vec3 way = to.subtract(from);
				take(thrown.hit, tick, into, phase, way.horizontalDistanceSqr() < 1.0E-5 ? box.getCenter().subtract(me) : way, grounded);
			}
		}

		private void take(Move.Hit hit, int tick, float into, int phase, Vec3 way, boolean grounded) {
			boolean flinch = tick >= safe || hit.ignoreIframes();
			float dealt = (float) damage.applyAsDouble(hit);
			if (!flinch && dealt <= hurt) return;
			taken.add(new Taken(tick + into, flinch ? dealt : dealt - hurt, hit.hitstun(), flinch));
			hurt = dealt;
			carried |= run.move.carries(phase);
			if (!flinch) return;
			safe = tick + RED;
			double strength = KNOCKBACK * hit.knockback();
			if (strength <= 0) return;
			Vec3 push = way.multiply(1, 0, 1).normalize().scale(strength);
			speed = new Vec3(speed.x / 2 + push.x, grounded ? Math.min(0.4, speed.y / 2 + strength) : speed.y, speed.z / 2 + push.z);
		}
	}

	public Vec3 spot(float tick) {
		return Flight.between(spots, tick);
	}

	@Nullable
	public Taken hit(float tick) {
		Taken last = null;
		for (Taken hit : taken) {
			if (hit.at <= tick) last = hit;
		}
		return last;
	}

	public boolean red(float tick) {
		for (Taken hit : taken) {
			if (hit.flinch && hit.at <= tick && tick < hit.at + RED) return true;
		}
		return false;
	}
}
