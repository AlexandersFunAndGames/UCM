package com.alexander.ucm.editor.anim;

import com.alexander.ucm.anim.AnimationMovement;
import com.alexander.ucm.anim.AnimationSkip;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.Pass;
import com.alexander.ucm.move.Move;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// x forward, y up, z right. before is the speed it starts with, step is how far the animation gets in a tick.
// moments has the time for every skip row that doesn't wait for a landing, one without a time never skips
public record Walk(Vec3 before, float step, List<AnimationSkip> rows, Map<Integer, Float> moments, List<Vec3> spots, List<Vec3> speeds, Map<AnimationMovement, Vec3> starts, List<Span> skips) {
	// vanilla keeps pulling down by this while standing
	public static final Vec3 STANDING = new Vec3(0, -0.0784, 0);
	static final double AIR = 0.91, GROUND = 0.546;

	// seconds into the animation
	public record Span(float from, float to) {
	}

	public static Walk of(float length, List<AnimationMovement> rows) {
		return of(length, rows, List.of(), Map.of(), Vec3.ZERO, STANDING, 0.05F);
	}

	// same order as AnimationMovement.move, rows run after the mob's own tick
	public static Walk of(float length, List<AnimationMovement> rows, List<AnimationSkip> skipRows, Map<Integer, Float> moments, Vec3 start, Vec3 before, float step) {
		Vec3 at = start, speed = before;
		List<Vec3> spots = new ArrayList<>(), speeds = new ArrayList<>();
		Map<AnimationMovement, Vec3> starts = new HashMap<>();
		List<Span> skips = new ArrayList<>();
		boolean grounded = at.y == 0, floats = false, flew = false;
		// slightly past each tick, like Animator
		for (double from = -1, to = 1e-4; ; from = to, to = spots.size() * (double) step + 1e-4) {
			if (!spots.isEmpty()) {
				Vec3 next = moved(at, speed);
				boolean lands = at.y + speed.y < 0;
				speed = slowed(speed, grounded, next);
				grounded = lands;
				at = next;
			}
			flew |= at.y > 0;
			// an attack for the air also starts on the ground in here, it would skip right away
			AnimationSkip due = due(skipRows, moments, flew && grounded, to);
			if (due != null) {
				float left = spots.size() * step;
				if (left < due.to()) skips.add(new Span(left, due.to()));
				while (spots.size() * step < due.to() - 1e-5F) {
					spots.add(at);
					speeds.add(speed);
				}
				from = due.to() - Animator.JUST_BEFORE;
				to = spots.size() * (double) step + 1e-4;
			}
			for (AnimationMovement row : rows) {
				if (to < row.from() || from >= row.to()) continue;
				Move.Movement movement = row.movement();
				if (from < row.from()) {
					starts.put(row, at);
					floats = movement.floats(grounded);
					speed = (movement.reset() ? Vec3.ZERO : speed).add(movement.impulse());
				}
				float since = row.progress(from);
				if (!movement.moves(since)) continue;
				Vec3 way = movement.at(row.progress(to)).subtract(movement.at(since));
				if (!floats && grounded) way = way.add(0, -0.08, 0);
				grounded = at.y + way.y < 0;
				at = moved(at, way);
				speed = new Vec3(0, floats ? 0 : speed.y, 0);
			}
			spots.add(at);
			speeds.add(speed);
			if (to >= length) return new Walk(before, step, skipRows, moments, spots, speeds, starts, skips);
		}
	}

	@Nullable
	private static AnimationSkip due(List<AnimationSkip> rows, Map<Integer, Float> moments, boolean landed, double at) {
		Pass pass = new Pass(0, at, at);
		return rows.stream().filter(row -> row.holds(pass)
			&& (row.when() == AnimationSkip.When.LAND ? landed : at >= moments.getOrDefault(row.index(), Float.POSITIVE_INFINITY))).findFirst().orElse(null);
	}

	// the same skips without going anywhere
	public Walk still() {
		return new Walk(STANDING, step, rows, moments, List.of(spots.getFirst()), List.of(STANDING), Map.of(), skips);
	}

	// where the animation is after playing this long
	public float reached(float played) {
		for (Span skip : skips) {
			if (played >= skip.from) played += skip.to - skip.from;
		}
		return played;
	}

	// how long it takes to get there, a skipped part is over at once
	public float played(float time) {
		float played = time;
		for (Span skip : skips) {
			if (time > skip.from) played -= Math.min(time, skip.to) - skip.from;
		}
		return played;
	}

	// what runs between two played times, a skip splits it in two
	public List<Span> between(float from, float to) {
		List<Span> parts = new ArrayList<>();
		float at = reached(from), end = reached(to);
		for (Span skip : skips) {
			if (at >= skip.from || end < skip.from) continue;
			parts.add(new Span(at, skip.from));
			at = skip.to - 0.0001F;
		}
		parts.add(new Span(at, end));
		return parts;
	}

	@Nullable
	public Span skipped(float from, float to) {
		return skips.stream().filter(skip -> from < skip.from && to >= skip.from).findFirst().orElse(null);
	}

	static Vec3 moved(Vec3 from, Vec3 speed) {
		Vec3 to = from.add(speed);
		return to.y > 0 ? to : to.with(Direction.Axis.Y, 0);
	}

	// vanilla order, drag depends on where the tick started
	static Vec3 slowed(Vec3 speed, boolean grounded, Vec3 to) {
		double drag = grounded ? GROUND : AIR;
		return new Vec3(speed.x * drag, ((to.y == 0 ? 0 : speed.y) - 0.08) * 0.98, speed.z * drag);
	}

	static Vec3 between(List<Vec3> list, float tick) {
		int from = Mth.clamp((int) tick, 0, list.size() - 1);
		return list.get(from).lerp(list.get(Math.min(from + 1, list.size() - 1)), Mth.clamp(tick - from, 0, 1));
	}

	public Vec3 landing(AnimationMovement row) {
		return starts.keySet().stream()
			.filter(other -> other.from() > row.from())
			.min(Comparator.comparing(AnimationMovement::from))
			.map(starts::get)
			.orElse(spots.getLast());
	}

	public Vec3 origin(AnimationMovement row, float time) {
		// a row inside a skipped part never starts
		Vec3 start = starts.getOrDefault(row, at(row.from()));
		return row.movement().floats(start.y == 0) ? start : start.with(Direction.Axis.Y, at(time).y);
	}

	public Vec3 at(float time) {
		return between(spots, time / step);
	}

	public Vec3 speed(float time) {
		return speeds.get(Mth.clamp(Math.round(time / step), 0, speeds.size() - 1));
	}
}
