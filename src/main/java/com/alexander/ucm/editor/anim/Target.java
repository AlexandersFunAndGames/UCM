package com.alexander.ucm.editor.anim;

import com.alexander.ucm.move.Move;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.function.Function;

public final class Target {
	// leaves is in ticks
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

	private Target() {
	}
}
