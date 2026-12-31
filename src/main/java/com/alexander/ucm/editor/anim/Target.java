package com.alexander.ucm.editor.anim;

import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.function.Function;

public final class Target {
	// leaves is in ticks
	public record Thrown(Move.Hit hit, float leaves, Vec3 eyes, Function<Float, Vec3> chest) {
		private static final int STEPS = 8;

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

		// the tick it touches the box at, NaN if it doesn't in this time
		public float touched(AABB box, float from, float to, float turns) {
			float start = Math.max(from, leaves), step = (to - start) / STEPS;
			for (float tick = start; step > 0 && tick < to - step / 2; tick += step) {
				Vec3 was = at(tick, turns), now = at(tick + step, turns);
				if (was == null) return Float.NaN;
				if (now == null) now = hit.thrown().returns() ? chest.apply(tick + step) : was;
				Vec3 touch = Hits.touch(box, hit.thrown().width(), was, now);
				if (touch != null) return was.equals(now) ? tick : tick + step * (float) (touch.distanceTo(was) / now.distanceTo(was));
			}
			return Float.NaN;
		}
	}

	private Target() {
	}
}
