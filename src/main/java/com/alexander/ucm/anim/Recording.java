package com.alexander.ucm.anim;

import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.editor.anim.Clip;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import it.unimi.dsi.fastutil.floats.Float2FloatFunction;
import it.unimi.dsi.fastutil.floats.Float2ObjectFunction;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.IntStream;

// values are file units, step is in ticks
public final class Recording {
	private static final Easing[] EASINGS = {Easing.LINEAR, Easing.EASE_IN_OUT_SINE, Easing.EASE_IN_SINE, Easing.EASE_OUT_SINE, Easing.CATMULLROM};

	private static final int LOOP_CHECKS = 40;

	public record Track(String bone, Kind kind) {
		private float tolerance() {
			return switch (kind) {
				case ROTATION -> 0.3F;
				case POSITION -> 0.03F;
				case SCALE -> 0.005F;
			};
		}

		private float apart(float a, float b) {
			return kind == Kind.ROTATION ? Mth.wrapDegrees(a - b) : a - b;
		}
	}

	// easing is for the way into the key
	public record Key(float time, Vector3f value, Easing easing) {
	}

	private record Fit(Easing easing, float error, int worst) {
	}

	private final float step;
	private final Map<Track, List<Vector3f>> samples = new LinkedHashMap<>();

	public Recording(float step) {
		this.step = step;
	}

	public void add(Map<Track, Vector3f> pose) {
		pose.forEach((track, value) -> {
			List<Vector3f> values = samples.computeIfAbsent(track, t -> new ArrayList<>());
			if (track.kind == Kind.ROTATION && !values.isEmpty()) {
				Vector3f last = values.getLast();
				for (int axis = 0; axis < 3; axis++) value.setComponent(axis, last.get(axis) + Mth.wrapDegrees(value.get(axis) - last.get(axis)));
			}
			values.add(value);
		});
	}

	public boolean moves() {
		return samples.entrySet().stream().anyMatch(entry -> moves(entry.getKey(), entry.getValue()));
	}

	private static boolean moves(Track track, List<Vector3f> values) {
		float rest = track.kind == Kind.SCALE ? 1 : 0;
		for (Vector3f value : values) {
			for (int axis = 0; axis < 3; axis++) {
				if (Math.abs(value.get(axis) - rest) > track.tolerance()) return true;
			}
		}
		return false;
	}

	public int settled() {
		int settled = 0;
		for (Map.Entry<Track, List<Vector3f>> entry : samples.entrySet()) {
			List<Vector3f> values = entry.getValue();
			int i = values.size() - 1;
			while (i > 0 && values.get(i - 1).equals(values.getLast(), entry.getKey().tolerance())) i--;
			settled = Math.max(settled, i);
		}
		return settled;
	}

	public Recording until(int sample) {
		Recording cut = new Recording(step);
		samples.forEach((track, values) -> cut.samples.put(track, values.subList(0, sample + 1)));
		return cut;
	}

	// needs samples for twice max
	public float period(float max, Float2ObjectFunction<Map<Track, Vector3f>> source) {
		List<Axis> axes = axes();
		List<Map<Track, Vector3f>> starts = new ArrayList<>();
		for (int i = 0; i < LOOP_CHECKS; i++) starts.add(source.get(i * max / LOOP_CHECKS));
		int lags = (int) (max / step);
		float best = max, least = Float.MAX_VALUE;
		float before = 0, now = apart(axes, step);
		for (int lag = 1; lag < lags; lag++) {
			float after = apart(axes, (lag + 1) * step);
			if (now <= before && now <= after) {
				float rough = closest(lag * step, ticks -> apart(axes, ticks)), off = apart(axes, rough);
				// a leg that bounces off the ground falls between two samples
				if (off < 8) {
					float exact = closest(lag * step, ticks -> apart(axes, starts, source, max, ticks));
					if (apart(axes, starts, source, max, exact) < 1) return exact;
				}
				if (off < least) {
					least = off;
					best = rough;
				}
			}
			before = now;
			now = after;
		}
		return best;
	}

	private float closest(float ticks, Float2FloatFunction apart) {
		float low = ticks - step, high = ticks + step;
		for (int i = 0; i < 15; i++) {
			float a = Mth.lerp(1 / 3F, low, high), b = Mth.lerp(2 / 3F, low, high);
			if (apart.get(a) < apart.get(b)) high = b;
			else low = a;
		}
		return (low + high) / 2;
	}

	private record Axis(Track track, int axis, float[] values, float limit) {
		private float apart(float a, float b) {
			return Math.abs(track.apart(a, b)) / limit;
		}
	}

	private List<Axis> axes() {
		List<Axis> axes = new ArrayList<>();
		samples.forEach((track, list) -> {
			for (int axis = 0; axis < 3; axis++) {
				float[] values = new float[list.size()];
				float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
				for (int i = 0; i < values.length; i++) {
					values[i] = list.get(i).get(axis);
					min = Math.min(min, values[i]);
					max = Math.max(max, values[i]);
				}
				if (max - min > track.tolerance()) axes.add(new Axis(track, axis, values, Math.min(track.tolerance() * 3, (max - min) * 0.04F)));
			}
		});
		return axes;
	}

	private float apart(List<Axis> axes, float ticks) {
		int whole = (int) (ticks / step);
		float part = ticks / step - whole, worst = 0;
		for (Axis axis : axes) {
			float[] values = axis.values;
			for (int i = 0; i + whole + 2 < values.length; i++) {
				int at = i + whole;
				float later = part == 0 ? values[at] : Mth.catmullrom(part, values[Math.max(0, at - 1)], values[at], values[at + 1], values[at + 2]);
				worst = Math.max(worst, axis.apart(later, values[i]));
			}
		}
		return worst;
	}

	private static float apart(List<Axis> axes, List<Map<Track, Vector3f>> starts, Float2ObjectFunction<Map<Track, Vector3f>> source, float max, float ticks) {
		float worst = 0;
		for (int i = 0; i < LOOP_CHECKS; i++) {
			Map<Track, Vector3f> later = source.get(i * max / LOOP_CHECKS + ticks);
			for (Axis axis : axes) worst = Math.max(worst, axis.apart(later.get(axis.track).get(axis.axis), starts.get(i).get(axis.track).get(axis.axis)));
		}
		return worst;
	}

	public void close() {
		samples.forEach((track, values) -> {
			int last = values.size() - 1, from = last * 3 / 4;
			Vector3f start = values.getFirst(), end = values.getLast();
			Vector3f off = new Vector3f(track.apart(start.x, end.x), track.apart(start.y, end.y), track.apart(start.z, end.z));
			for (int i = from + 1; i <= last; i++) values.get(i).fma((float) Mth.smoothstep((i - from) / (double) (last - from)), off);
		});
	}

	public JsonObject json(boolean loop) {
		Map<Track, List<Key>> keys = new LinkedHashMap<>();
		TreeSet<Integer> used = new TreeSet<>();
		int[] last = {0};
		samples.forEach((track, values) -> {
			last[0] = values.size() - 1;
			if (moves(track, values)) keys.put(track, keys(values, track.tolerance(), tolerance(track, values), used));
		});
		return json(last[0] * step / 20, loop, keys);
	}

	private static float tolerance(Track track, List<Vector3f> values) {
		Vector3f min = new Vector3f(Float.MAX_VALUE), max = new Vector3f(-Float.MAX_VALUE);
		for (Vector3f value : values) {
			min.min(value);
			max.max(value);
		}
		max.sub(min);
		return Mth.clamp(max.get(max.maxComponent()) * 0.02F, track.tolerance(), track.tolerance() * 3);
	}

	private List<Key> keys(List<Vector3f> values, float still, float tolerance, TreeSet<Integer> used) {
		TreeSet<Integer> turns = turns(values, tolerance);
		List<Integer> at = eased(values, turns, tolerance), thinned = thinned(values, turns, tolerance);
		if (thinned.size() < at.size()) at = thinned;
		share(values, at, tolerance, used);
		if (at.size() == 2 && values.getFirst().equals(values.getLast(), still)) return List.of(key(values, 0, Easing.LINEAR));
		used.addAll(at);
		List<Key> keys = new ArrayList<>();
		keys.add(key(values, 0, Easing.LINEAR));
		for (int i = 1; i < at.size(); i++) keys.add(key(values, at.get(i), fit(values, at, i).easing));
		return keys;
	}

	private Key key(List<Vector3f> values, int at, Easing easing) {
		return new Key(at * step / 20, values.get(at), easing);
	}

	private static TreeSet<Integer> turns(List<Vector3f> values, float tolerance) {
		TreeSet<Integer> turns = new TreeSet<>(List.of(0, values.size() - 1));
		for (int axis = 0; axis < 3; axis++) {
			int top = 0, bottom = 0, way = 0;
			for (int i = 1; i < values.size(); i++) {
				float value = values.get(i).get(axis);
				if (value > values.get(top).get(axis)) top = i;
				if (value < values.get(bottom).get(axis)) bottom = i;
				if (way >= 0 && values.get(top).get(axis) - value > tolerance) {
					if (way > 0) turns.add(top);
					way = -1;
					bottom = i;
				} else if (way <= 0 && value - values.get(bottom).get(axis) > tolerance) {
					if (way < 0) turns.add(bottom);
					way = 1;
					top = i;
				}
			}
		}
		return turns;
	}

	private static List<Integer> eased(List<Vector3f> values, TreeSet<Integer> turns, float tolerance) {
		List<Integer> at = new ArrayList<>(turns);
		for (int i = 1; i < at.size(); ) {
			Fit fit = fit(values, at, i);
			if (fit.error > tolerance) {
				at.add(i, fit.worst);
				// a previous catmullrom segment depends on this key too
				i = Math.max(1, i - 1);
			} else {
				i++;
			}
		}
		for (int i = 1; i + 1 < at.size(); ) {
			if (without(values, at, i) > tolerance) i++;
			else at.remove(i);
		}
		return at;
	}

	private static List<Integer> thinned(List<Vector3f> values, TreeSet<Integer> turns, float tolerance) {
		List<Integer> at = new ArrayList<>(IntStream.range(0, values.size()).boxed().toList());
		for (Set<Integer> keep : List.of(turns, Set.<Integer>of())) {
			List<Float> missed = new ArrayList<>();
			for (int i = 0; i < at.size(); i++) missed.add(missed(values, at, i, keep));
			while (true) {
				int least = missed.indexOf(Collections.min(missed));
				if (missed.get(least) > tolerance) break;
				at.remove(least);
				missed.remove(least);
				for (int i = Math.max(0, least - 3); i < Math.min(at.size(), least + 3); i++) missed.set(i, missed(values, at, i, keep));
			}
		}
		return at;
	}

	private static float missed(List<Vector3f> values, List<Integer> at, int i, Set<Integer> keep) {
		return i == 0 || i == at.size() - 1 || keep.contains(at.get(i)) ? Float.MAX_VALUE : without(values, at, i);
	}

	private static float without(List<Vector3f> values, List<Integer> at, int i) {
		List<Integer> left = new ArrayList<>(at.subList(Math.max(0, i - 3), Math.min(at.size(), i + 5)));
		left.remove(Math.min(i, 3));
		return error(values, left, Math.min(i, 3));
	}

	private static float error(List<Vector3f> values, List<Integer> at, int i) {
		float error = 0;
		for (int j = Math.max(1, i - 1); j < Math.min(at.size(), i + 3); j++) error = Math.max(error, fit(values, at, j).error);
		return error;
	}

	private static void share(List<Vector3f> values, List<Integer> at, float tolerance, TreeSet<Integer> used) {
		for (int i = 1; i + 1 < at.size(); i++) {
			int own = at.get(i);
			if (used.contains(own)) continue;
			for (int near : used.subSet(Math.max(at.get(i - 1) + 1, own - 3), Math.min(at.get(i + 1), own + 4))) {
				at.set(i, near);
				if (error(values, at, i) <= tolerance) break;
				at.set(i, own);
			}
		}
	}

	private static Fit fit(List<Vector3f> values, List<Integer> at, int i) {
		int from = at.get(i - 1), to = at.get(i);
		Vector3f before = values.get(at.get(Math.max(0, i - 2))), a = values.get(from),
			b = values.get(to), after = values.get(at.get(Math.min(at.size() - 1, i + 1)));
		Easing best = Easing.LINEAR;
		float least = Float.MAX_VALUE;
		int corner = from;
		Vector3f value = new Vector3f();
		for (Easing easing : EASINGS) {
			float error = 0;
			for (int j = from + 1; j < to; j++) {
				float alpha = (j - from) / (float) (to - from);
				if (easing == Easing.CATMULLROM) {
					for (int axis = 0; axis < 3; axis++) value.setComponent(axis, Mth.catmullrom(alpha, before.get(axis), a.get(axis), b.get(axis), after.get(axis)));
				} else {
					a.lerp(b, easing.apply(alpha, Float.NaN), value);
				}
				float off = off(value, values.get(j));
				if (off <= error) continue;
				error = off;
				if (easing == Easing.LINEAR) corner = j;
			}
			if (error < least) {
				least = error;
				best = easing;
			}
		}
		return new Fit(best, least, corner);
	}

	private static float off(Vector3f a, Vector3f b) {
		return Math.max(Math.abs(a.x - b.x), Math.max(Math.abs(a.y - b.y), Math.abs(a.z - b.z)));
	}

	public static JsonObject json(float length, boolean loop, Map<Track, List<Key>> tracks) {
		JsonObject bones = new JsonObject();
		tracks.forEach((track, keys) -> {
			JsonObject channel = new JsonObject();
			for (Key key : keys) channel.add(Double.toString(round(key.time)), json(key));
			if (!bones.has(track.bone)) bones.add(track.bone, new JsonObject());
			bones.getAsJsonObject(track.bone).add(track.kind.key(), channel);
		});
		JsonObject json = new JsonObject();
		json.addProperty("animation_length", round(length));
		json.addProperty("loop", loop);
		json.add("bones", bones);
		return json;
	}

	private static JsonElement json(Key key) {
		JsonArray vector = new JsonArray();
		for (int axis = 0; axis < 3; axis++) vector.add(round(key.value.get(axis)));
		if (key.easing == Easing.LINEAR) return vector;
		JsonObject json = new JsonObject();
		json.add("vector", vector);
		json.addProperty("easing", Clip.name(key.easing));
		return json;
	}

	private static double round(float value) {
		return Math.round(value * 10000.0) / 10000.0;
	}
}
