package com.alexander.ucm.editor.anim;

import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.editor.anim.BladeAim.Turn;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

// the rests are what the model adds on top of the keys
public record BladeKeys(Clip clip, String arm, String item, Vector3f armRest, Vector3f itemRest) {
	public record Stretch(float from, float to, int room, Easing easing, float easingArg) {
	}

	public List<Float> times() {
		return Stream.of(arm, item).flatMap(bone -> clip.times(bone, Kind.ROTATION).stream()).distinct().sorted().toList();
	}

	public Turn turn(float time) {
		return new Turn(BladeAim.quaternion(angles(arm, time)), BladeAim.quaternion(angles(item, time)));
	}

	private Vector3f angles(String bone, float time) {
		return new Vector3f(clip.value(bone, Kind.ROTATION, time)).mul(Mth.DEG_TO_RAD).add(rest(bone));
	}

	private Vector3f rest(String bone) {
		return bone.equals(arm) ? armRest : itemRest;
	}

	public void turn(float time, Turn to) {
		write(arm, time, to.arm(), angles(arm, time));
		write(item, time, to.item(), angles(item, time));
	}

	private Vector3f write(String bone, float time, Quaternionf turned, Vector3f near) {
		Vector3f angles = Euler.near(turned, near, new Vector3f());
		write(bone, time, angles);
		return angles;
	}

	private void write(String bone, float time, Vector3f angles) {
		Vector3f value = new Vector3f(angles).sub(rest(bone)).mul(Mth.RAD_TO_DEG * 10).round().div(10);
		clip.set(bone, Kind.ROTATION, time, value.x, value.y, value.z);
	}

	@Nullable
	public Stretch stretch(float time) {
		List<Float> keys = times();
		for (int i = 1; i < keys.size(); i++) {
			float from = keys.get(i - 1), to = keys.get(i);
			if (time < from - Clip.SAME_TIME || time > to - Clip.SAME_TIME) continue;
			int room = Math.min(6, Mth.ceil((to - from) / 0.05F - 0.01F) - 1);
			if (room < 1 || clip.jumps(arm, Kind.ROTATION, from, to) || clip.jumps(item, Kind.ROTATION, from, to)) return null;
			String eased = Float.isNaN(clip.keyAt(arm, Kind.ROTATION, to)) ? item : arm;
			return new Stretch(from, to, room, clip.easing(eased, Kind.ROTATION, to), clip.easingArg(eased, Kind.ROTATION, to));
		}
		return null;
	}

	public boolean canArc(Stretch stretch) {
		return arc(arm, stretch) != null && arc(item, stretch) != null;
	}

	@Nullable
	private List<Vector3f> arc(String bone, Stretch stretch) {
		return BladeAim.arc(angles(bone, stretch.from), angles(bone, stretch.to), stretch.room);
	}

	public void arc(Stretch stretch) {
		for (String bone : List.of(arm, item)) {
			if (clip.times(bone, Kind.ROTATION).isEmpty()) continue;
			List<Vector3f> between = arc(bone, stretch);
			float[] ends = {stretch.from, stretch.to};
			float[][] values = {clip.value(bone, Kind.ROTATION, stretch.from), clip.value(bone, Kind.ROTATION, stretch.to)};
			for (int i = 0; i < 2; i++) {
				if (Float.isNaN(clip.keyAt(bone, Kind.ROTATION, ends[i]))) clip.set(bone, Kind.ROTATION, ends[i], values[i][0], values[i][1], values[i][2]);
			}
			for (int i = 0; i < between.size(); i++) {
				float time = Mth.lerp(when(stretch, (i + 1F) / (between.size() + 1)), stretch.from, stretch.to);
				write(bone, time, between.get(i));
				// a smooth key before it would bend the first segment
				if (i == 0) clip.easing(bone, Kind.ROTATION, time, Easing.LINEAR);
			}
			clip.easing(bone, Kind.ROTATION, stretch.to, Easing.LINEAR);
		}
	}

	// back and bounce pass some values twice, take the first time
	private static float when(Stretch stretch, float part) {
		float time = 0;
		while (time < 1 && stretch.easing.apply(time, stretch.easingArg) < part) time += 1 / 4096F;
		return time;
	}

	public void edge(List<Float> times, Vector3f tip, Vector3f edge, Function<Float, Vector3f> travel) {
		List<Vector3f> old = times.stream().map(time -> angles(item, time)).toList();
		float[] rolls = new float[times.size()], off = off(times, tip, edge, travel);
		float most = -1;
		for (float roll : off) {
			if (Math.abs(roll) > most) most = Math.abs(roll);
		}
		if (most < 0) return;
		if (most < Mth.DEG_TO_RAD) {
			Arrays.fill(rolls, Mth.PI);
			roll(times, old, rolls, tip);
			return;
		}
		// rolling also bends the tip path, so converge over a few rounds
		for (int round = 0; round < 8; round++) {
			follow(rolls, off);
			roll(times, old, rolls, tip);
			off = off(times, tip, edge, travel);
		}
	}

	private float[] off(List<Float> times, Vector3f tip, Vector3f edge, Function<Float, Vector3f> travel) {
		float[] off = new float[times.size()];
		for (int i = 0; i < off.length; i++) off[i] = BladeAim.roll(turn(times.get(i)).item(), tip, edge, travel.apply(times.get(i)));
		return off;
	}

	private static void follow(float[] rolls, float[] off) {
		int first = 0;
		while (first < off.length && Float.isNaN(off[first])) first++;
		if (first == off.length) return;
		rolls[first] += off[first] / 2;
		Arrays.fill(rolls, 0, first, rolls[first]);
		for (int i = first + 1; i < off.length; i++) {
			if (Float.isNaN(off[i])) {
				rolls[i] = rolls[i - 1];
				continue;
			}
			rolls[i] += off[i] / 2;
			rolls[i] -= Math.round((rolls[i] - rolls[i - 1]) / Mth.PI) * Mth.PI;
		}
	}

	private void roll(List<Float> times, List<Vector3f> old, float[] rolls, Vector3f tip) {
		// exactly half a turn is ambiguous, leaning toward 0 stops winding up
		Vector3f along = tip.normalize(new Vector3f()), near = angles(item, times.getFirst()).mul(0.99F);
		for (int i = 0; i < rolls.length; i++) {
			Quaternionf before = BladeAim.quaternion(old.get(i));
			Vector3f spin = i > 0 ? new Vector3f(old.get(i)).sub(old.get(i - 1)) : new Vector3f();
			if (Math.abs(spin.get(spin.maxComponent())) > 170 * Mth.DEG_TO_RAD) near.add(spin);
			near = write(item, times.get(i), before.rotateAxis(rolls[i], along), near);
		}
	}
}
