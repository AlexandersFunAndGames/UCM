package com.alexander.ucm.editor.anim;

import com.alexander.ucm.anim.AnimationMovement;
import com.alexander.ucm.move.Move;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// x forward, y up, z right
public record Walk(List<Vec3> spots, Map<AnimationMovement, Vec3> starts) {
	// vanilla keeps pulling down by this while standing
	static final double STANDING = -0.0784;
	static final double AIR = 0.91, GROUND = 0.546;

	// same order as AnimationMovement.move, rows run after the mob's own tick
	public static Walk of(float length, List<AnimationMovement> rows) {
		List<Vec3> spots = new ArrayList<>();
		Map<AnimationMovement, Vec3> starts = new HashMap<>();
		Vec3 at = Vec3.ZERO, speed = new Vec3(0, STANDING, 0);
		boolean grounded = true, floats = false;
		// slightly past each tick, like Animator
		for (double from = -1, to = 1e-4; ; from = to, to = spots.size() / 20.0 + 1e-4) {
			if (!spots.isEmpty()) {
				Vec3 next = moved(at, speed);
				boolean lands = at.y + speed.y < 0;
				speed = slowed(speed, grounded, next);
				grounded = lands;
				at = next;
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
			if (to >= length) return new Walk(spots, starts);
		}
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
		Vec3 start = starts.get(row);
		return row.movement().floats(start.y == 0) ? start : start.with(Direction.Axis.Y, at(time).y);
	}

	public Vec3 at(float time) {
		return between(spots, time * 20);
	}
}
