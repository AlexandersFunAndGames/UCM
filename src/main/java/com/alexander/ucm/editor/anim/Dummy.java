package com.alexander.ucm.editor.anim;

import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.move.Blade;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Function;

public record Dummy(Walk walk, EntityDimensions you) {
	private static final int STEPS = 8;

	// NaN if it doesn't touch the box in this part of the animation
	public float inside(HitboxRow row, Walk.Span part, AABB box) {
		float from = Math.max(row.from(), part.from()), to = Math.min(row.to(), part.to()), last = from;
		if (from >= to) return Float.NaN;
		for (int i = 0; i <= STEPS; i++) {
			float time = from + (to - from) * i / STEPS;
			Vec3 me = place(time), eye = me.add(0, you.eyeHeight(), 0);
			for (Move.Area area : row.hit().path(row.progress(last), row.progress(time))) {
				if (Hits.inside(area, eye, 0, you.makeBoundingBox(me), box)) return time;
			}
			last = time;
		}
		return Float.NaN;
	}

	// blades are spread evenly over the part
	public float cut(HitboxRow row, Walk.Span part, double reach, List<Blade> blades, AABB box) {
		int first = -1;
		for (int i = 0; i < blades.size(); i++) {
			float time = part.from() + (part.to() - part.from()) * i / (blades.size() - 1);
			if (time < row.from() - 1e-5F || time > row.to() + 1e-5F) continue;
			if (first < 0) first = i;
			Vec3 eye = place(time).add(0, you.eyeHeight(), 0);
			if (!Hits.along(eye, row.hit(), reach, box, 0)) continue;
			List<Blade> swung = blades.subList(Math.max(first, i - 1), i + 1);
			if (!Hits.struck(eye, 0, 0, swung, reach, List.of(box), Function.identity()).isEmpty()) return time;
		}
		return Float.NaN;
	}

	// world axes, you look along +z
	private Vec3 place(float time) {
		return Move.Movement.turned(walk.at(time), 0);
	}
}
