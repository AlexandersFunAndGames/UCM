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
import java.util.function.IntFunction;

public record Dummy(Walk walk, EntityDimensions you, EntityDimensions them, double away) {
	private static final int STEPS = 8;

	// NaN if never, throws can outlast the animation
	public float touched(HitboxRow row, double reach, IntFunction<List<Blade>> swing) {
		if (row.hit().thrown() != null) return thrown(row);
		for (int tick = (int) (row.from() * 20); tick < row.to() * 20; tick++) {
			float time = row.blade() ? cut(row, tick, reach, swing.apply(tick)) : inside(row, tick);
			if (!Float.isNaN(time)) return time;
		}
		return Float.NaN;
	}

	private float inside(HitboxRow row, int tick) {
		float from = Math.max(row.from(), tick / 20F), to = Math.min(row.to(), (tick + 1) / 20F), last = from;
		for (int i = 0; i <= STEPS; i++) {
			float time = from + (to - from) * i / STEPS;
			Vec3 me = place(time), eye = me.add(0, you.eyeHeight(), 0);
			AABB self = you.makeBoundingBox(me);
			for (Move.Area area : row.hit().path(row.progress(last), row.progress(time))) {
				if (Hits.inside(area, eye, 0, self, box())) return time;
			}
			last = time;
		}
		return Float.NaN;
	}

	private float cut(HitboxRow row, int tick, double reach, List<Blade> blades) {
		int first = -1;
		for (int i = 0; i < blades.size(); i++) {
			float time = (tick + i / (blades.size() - 1F)) / 20;
			if (time < row.from() - 1e-5F || time > row.to() + 1e-5F) continue;
			if (first < 0) first = i;
			Vec3 eye = place(time).add(0, you.eyeHeight(), 0);
			if (!Hits.along(eye, row.hit(), reach, box(), 0)) continue;
			List<Blade> swung = blades.subList(Math.max(first, i - 1), i + 1);
			if (!Hits.struck(eye, 0, 0, swung, reach, List.of(box()), Function.identity()).isEmpty()) return time;
		}
		return Float.NaN;
	}

	// straight out, then homes on your chest like ThrownWeapon
	private float thrown(HitboxRow row) {
		float speed = row.hit().thrown().speed(), width = row.hit().thrown().width(), range = row.hit().area().range(), tick = row.from() * 20;
		Vec3 from = place(row.from()).add(0, you.eyeHeight(), 0), to = from.add(0, 0, range);
		Vec3 touch = Hits.touch(box(), width, from, to);
		if (touch != null) return (tick + (float) touch.distanceTo(from) / speed) / 20;
		if (!row.hit().thrown().returns()) return Float.NaN;
		for (tick += range / speed; ; tick++) {
			from = to;
			Vec3 chest = place(tick / 20).add(0, you.height() * 0.6, 0);
			double left = from.distanceTo(chest);
			to = left > speed ? from.lerp(chest, speed / left) : chest;
			touch = Hits.touch(box(), width, from, to);
			if (touch != null) return (tick + (float) touch.distanceTo(from) / speed) / 20;
			if (left <= speed) return Float.NaN;
		}
	}

	private Vec3 place(float time) {
		return Move.Movement.turned(walk.at(time), 0);
	}

	// world axes, you look along +z
	private AABB box() {
		return them.makeBoundingBox(0, 0, away);
	}
}
