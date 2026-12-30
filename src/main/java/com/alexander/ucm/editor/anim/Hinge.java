package com.alexander.ucm.editor.anim;

import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.editor.anim.Clip.Key;
import com.alexander.ucm.editor.anim.Clip.Track;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Stream;

public record Hinge(Clip clip, String bone, Vector3f point, List<String> along, List<String> still,
		Function<Float, Map<String, Joint>> poses, Map<Key, Baked> baked) {
	private static final float STEP = 0.025F, MOST_OFF = 0.1F, MOST_TURNED = 0.5F;

	// ModelPart pixels and radians, parent maps to the scene
	public record Joint(Matrix4f parent, Vector3f restPosition, Vector3f restRotation, Vector3f position, Vector3f rotation) {
		private Joint at(Vector3f position, Vector3f rotation) {
			return new Joint(parent, restPosition, restRotation, position, rotation);
		}

		private Joint under(Matrix4f parent) {
			return new Joint(parent, restPosition, restRotation, position, rotation);
		}

		private Matrix4f matrix() {
			return new Matrix4f(parent).translate(position.x / 16, position.y / 16, position.z / 16).rotateZYX(rotation.z, rotation.y, rotation.x);
		}

		private Joint around(Vector3f around, Vector3f there, Vector3f rotation) {
			return at(new Vector3f(there).sub(turned(around, rotation)), rotation);
		}

		private Vector3f spot(Vector3f point) {
			return turned(point, rotation).add(position);
		}

		private static Vector3f turned(Vector3f point, Vector3f rotation) {
			return BladeAim.quaternion(rotation).transform(point, new Vector3f());
		}

		private Joint moved(Matrix4f to, Vector3f near) {
			Matrix4f local = new Matrix4f(parent).invert().mul(to);
			if (!local.isFinite()) return this;
			return at(local.getTranslation(new Vector3f()).mul(16), Euler.near(local.getUnnormalizedRotation(new Quaternionf()), near, new Vector3f()));
		}

		private Vector3f value(Kind kind) {
			boolean turns = kind == Kind.ROTATION;
			Vector3f value = new Vector3f(turns ? rotation : position).sub(turns ? restRotation : restPosition);
			return value.div(kind.factor(0), kind.factor(1), kind.factor(2));
		}
	}

	public record Baked(Vector3f value, @Nullable Vector3f before) {
	}

	public List<Float> times() {
		return Stream.of(new Track(bone, Kind.ROTATION), new Track(bone, Kind.POSITION))
			.flatMap(track -> clip.times(track.bone(), track.kind()).stream().filter(time -> !isBaked(new Key(track, time))))
			.distinct().sorted().toList();
	}

	// a baked key the user changed counts as theirs
	private boolean isBaked(Key key) {
		Baked was = baked.get(key);
		return was != null && value(key).distance(was.value) < 0.02F;
	}

	private Vector3f value(Key key) {
		return new Vector3f(clip.value(key.track().bone(), key.track().kind(), key.time()));
	}

	private List<Track> tracks() {
		return Stream.of(List.of(bone), along, still).flatMap(List::stream)
			.flatMap(name -> Stream.of(new Track(name, Kind.ROTATION), new Track(name, Kind.POSITION)))
			.toList();
	}

	public void set(Map<String, Joint> from, Kind kind, float time, Vector3f value) {
		Joint start = from.get(bone);
		Vector3f rest = kind == Kind.ROTATION ? start.restRotation : start.restPosition;
		Vector3f to = new Vector3f(value).mul(kind.factor(0), kind.factor(1), kind.factor(2)).add(rest);
		Matrix4f back = start.matrix().invert();
		Map<Track, Vector3f> values = new LinkedHashMap<>();
		Joint end = kind == Kind.ROTATION ? start.around(point, start.spot(point), to) : start.at(to, start.rotation);
		put(values, bone, end);
		values.put(new Track(bone, kind), value);
		// big turns go in small steps, so followers don't go the short way around
		int steps = 1 + (int) (new Vector3f(end.rotation).sub(start.rotation).length() * Mth.RAD_TO_DEG / 5);
		for (String other : along) {
			Joint joint = from.get(other);
			Matrix4f held = new Matrix4f(back).mul(joint.matrix());
			for (int i = 1; i <= steps; i++) {
				joint = joint.moved(part(start, end, (float) i / steps).matrix().mul(held), joint.rotation);
			}
			put(values, other, joint);
		}
		for (String other : still) {
			Joint joint = from.get(other);
			Matrix4f there = joint.matrix(), above = new Matrix4f(back).mul(joint.parent);
			for (int i = 1; i <= steps; i++) {
				joint = joint.under(part(start, end, (float) i / steps).matrix().mul(above)).moved(there, joint.rotation);
			}
			put(values, other, joint);
		}
		clip.grouped(() -> {
			pin(time);
			write(values, time);
		});
	}

	private static Joint part(Joint start, Joint end, float done) {
		return start.at(end.position, new Vector3f(start.rotation).lerp(end.rotation, done));
	}

	private static void put(Map<Track, Vector3f> values, String name, Joint joint) {
		for (Kind kind : List.of(Kind.ROTATION, Kind.POSITION)) values.put(new Track(name, kind), joint.value(kind));
	}

	private void write(Map<Track, Vector3f> values, float time) {
		Map<Key, Vector3f> keys = new HashMap<>();
		values.forEach((track, value) -> keys.put(new Key(track, time), rounded(value)));
		clip.set(keys);
	}

	private static Vector3f rounded(Vector3f value) {
		return new Vector3f(value).mul(100).round().div(100);
	}

	// keys the neighboring times first, or bones without a key there move early
	private void pin(float time) {
		TreeSet<Float> keys = new TreeSet<>(times());
		Float before = keys.lower(time - Clip.SAME_TIME), after = keys.higher(time + Clip.SAME_TIME);
		Map<Key, Vector3f> pins = new HashMap<>();
		for (Track track : tracks()) {
			List<Float> own = clip.times(track.bone(), track.kind());
			if (before != null && own.stream().noneMatch(key -> key > before - Clip.SAME_TIME && key < time - Clip.SAME_TIME)) {
				pins.put(new Key(track, before), value(new Key(track, before)));
			}
			if (after != null && own.stream().noneMatch(key -> key < after + Clip.SAME_TIME && key > time + Clip.SAME_TIME)) {
				pins.put(new Key(track, after), value(new Key(track, after)));
			}
		}
		clip.set(pins);
	}

	// position keys lerp linearly, add keys where that drifts
	@Nullable
	public String bake(List<Float> times) {
		List<String> problems = new ArrayList<>();
		clip.grouped(() -> {
			for (int i = 1; i < times.size(); i++) {
				String problem = bake(times.get(i - 1), times.get(i));
				if (problem != null) problems.add(problem);
			}
		});
		return problems.isEmpty() ? null : problems.getFirst();
	}

	private void unbake(float from, float to) {
		List<Key> gone = new ArrayList<>();
		Map<Key, Vector3f> back = new HashMap<>();
		for (Track track : tracks()) {
			for (float time : clip.times(track.bone(), track.kind())) {
				Key key = new Key(track, time);
				if (time < from + Clip.SAME_TIME || time > to - Clip.SAME_TIME || !isBaked(key)) continue;
				if (baked.get(key).before == null) gone.add(key);
				else back.put(key, baked.get(key).before);
			}
		}
		clip.delete(gone);
		clip.set(back);
	}

	private boolean steps(Track track, float from, float to) {
		float last = from;
		for (float key : clip.times(track.bone(), track.kind())) {
			if (key < from + Clip.SAME_TIME || key > to - Clip.SAME_TIME) continue;
			if (clip.jumps(track.bone(), track.kind(), last, key)) return true;
			last = key;
		}
		return clip.jumps(track.bone(), track.kind(), last, to);
	}

	@Nullable
	private String bake(float from, float to) {
		if (tracks().stream().anyMatch(track -> steps(track, from, to))) return "step";
		unbake(from, to);
		TreeSet<Float> own = new TreeSet<>();
		for (Track track : tracks()) {
			clip.times(track.bone(), track.kind()).stream().filter(key -> key > from + Clip.SAME_TIME && key < to - Clip.SAME_TIME).forEach(own::add);
		}
		TreeSet<Float> grid = new TreeSet<>(own);
		int steps = Mth.ceil((to - from) / STEP - 0.01F);
		for (int i = 1; i < steps; i++) {
			float time = Math.round((from + (to - from) * i / steps) * 10000) / 10000F;
			if (own.stream().noneMatch(key -> Math.abs(key - time) < 0.01F)) grid.add(time);
		}
		grid.add(from);
		grid.add(to);

		TreeMap<Float, Map<String, Joint>> seen = new TreeMap<>();
		for (float time : grid) seen.put(time, poses.apply(time));
		// some renderers don't draw every bone all the time
		if (seen.values().stream().anyMatch(pose -> pose.size() <= along.size() + still.size())) return "hidden";
		List<Float> at = List.copyOf(grid);
		List<Map<Track, Vector3f>> wanted = wanted(at, seen);
		if (off(wanted.getLast(), values(seen.get(to))) > 1) return "too_far";
		boolean fine = true;
		for (int i = 0; i < at.size(); i++) fine &= off(wanted.get(i), values(seen.get(at.get(i)))) <= 1;
		if (fine) return null;

		TreeSet<Integer> picked = new TreeSet<>(List.of(0, at.size() - 1));
		for (float key : own) picked.add(at.indexOf(key));
		for (int start : List.copyOf(picked)) if (picked.higher(start) != null) split(at, wanted, start, picked.higher(start), picked);
		List<Key> written = new ArrayList<>();
		for (int i : picked) {
			Map<Track, Vector3f> values = new LinkedHashMap<>(wanted.get(i));
			boolean end = i == 0 || i == at.size() - 1;
			values.keySet().removeIf(track -> end && !Float.isNaN(clip.keyAt(track.bone(), track.kind(), at.get(i))));
			float time = at.get(i);
			if (!end) values.forEach((track, value) -> {
				Key key = new Key(track, time);
				baked.put(key, new Baked(rounded(value), Float.isNaN(clip.keyAt(track.bone(), track.kind(), time)) ? null : value(key)));
			});
			write(values, time);
			if (i > 0) wanted.get(i).keySet().forEach(track -> written.add(new Key(track, clip.keyAt(track.bone(), track.kind(), time))));
		}
		clip.easing(written, Easing.LINEAR);
		return null;
	}

	private List<Map<Track, Vector3f>> wanted(List<Float> at, TreeMap<Float, Map<String, Joint>> seen) {
		Joint first = seen.firstEntry().getValue().get(bone), last = seen.lastEntry().getValue().get(bone);
		Map<String, TreeMap<Float, Matrix4f>> held = new HashMap<>();
		Map<String, Vector3f> near = new HashMap<>();
		for (String other : along) held.put(other, held(seen, other, pose -> pose.get(bone).matrix()));
		Matrix4f start = new Matrix4f(first.parent).invert().mul(first.matrix());
		for (String other : still) held.put(other, held(seen, other, pose -> unturned(pose, other, start)));
		held.keySet().forEach(other -> near.put(other, seen.firstEntry().getValue().get(other).rotation));
		List<Map<Track, Vector3f>> wanted = new ArrayList<>();
		for (float time : at) {
			Map<String, Joint> pose = seen.get(time);
			float done = done(first, last, pose.get(bone), (time - at.getFirst()) / (at.getLast() - at.getFirst()));
			Joint turned = pose.get(bone).around(point, first.spot(point).lerp(last.spot(point), done), pose.get(bone).rotation);
			Map<Track, Vector3f> values = new LinkedHashMap<>();
			values.put(new Track(bone, Kind.POSITION), turned.value(Kind.POSITION));
			held.forEach((other, keys) -> {
				float before = keys.floorKey(time), after = keys.ceilingKey(time);
				float part = before == after ? 0 : keys.size() == 2 ? done : (time - before) / (after - before);
				Joint joint = pose.get(other);
				Matrix4f frame = turned.matrix();
				if (still.contains(other)) {
					joint = joint.under(turned.matrix().mul(pose.get(bone).matrix().invert()).mul(joint.parent));
					frame = unturned(pose, other, start);
				}
				joint = joint.moved(frame.mul(between(keys.get(before), keys.get(after), part)), near.get(other));
				near.put(other, joint.rotation);
				put(values, other, joint);
			});
			wanted.add(values);
		}
		return wanted;
	}

	// where the still bone's parent would be if the bone never turned
	private Matrix4f unturned(Map<String, Joint> pose, String other, Matrix4f start) {
		Joint turned = pose.get(bone);
		return new Matrix4f(turned.parent).mul(start).mul(turned.matrix().invert()).mul(pose.get(other).parent);
	}

	// the bone's place inside frame, at its own keys and at both ends
	private TreeMap<Float, Matrix4f> held(TreeMap<Float, Map<String, Joint>> seen, String other, Function<Map<String, Joint>, Matrix4f> frame) {
		TreeMap<Float, Matrix4f> keys = new TreeMap<>();
		seen.forEach((time, pose) -> {
			boolean keyed = Stream.of(Kind.ROTATION, Kind.POSITION).anyMatch(kind -> !Float.isNaN(clip.keyAt(other, kind, time)));
			if (keyed || time.equals(seen.firstKey()) || time.equals(seen.lastKey())) {
				keys.put(time, new Matrix4f(frame.apply(pose)).invert().mul(pose.get(other).matrix()));
			}
		});
		return keys;
	}

	private static Matrix4f between(Matrix4f from, Matrix4f to, float part) {
		Quaternionf turn = from.getUnnormalizedRotation(new Quaternionf()).slerp(to.getUnnormalizedRotation(new Quaternionf()), part);
		return new Matrix4f().translation(from.getTranslation(new Vector3f()).lerp(to.getTranslation(new Vector3f()), part)).rotate(turn);
	}

	private static float done(Joint first, Joint last, Joint now, float time) {
		for (Kind kind : List.of(Kind.ROTATION, Kind.POSITION)) {
			Vector3f way = last.value(kind).sub(first.value(kind));
			if (way.lengthSquared() > 1e-4F) return now.value(kind).sub(first.value(kind)).dot(way) / way.lengthSquared();
		}
		return time;
	}

	private static void split(List<Float> at, List<Map<Track, Vector3f>> wanted, int from, int to, TreeSet<Integer> picked) {
		int worst = -1;
		float most = 1;
		for (int i = from + 1; i < to; i++) {
			float part = (at.get(i) - at.get(from)) / (at.get(to) - at.get(from));
			Map<Track, Vector3f> line = new HashMap<>();
			wanted.get(from).forEach((track, value) -> line.put(track, value.lerp(wanted.get(to).get(track), part, new Vector3f())));
			float off = off(wanted.get(i), line);
			if (off <= most) continue;
			most = off;
			worst = i;
		}
		if (worst < 0) return;
		picked.add(worst);
		split(at, wanted, from, worst, picked);
		split(at, wanted, worst, to, picked);
	}

	private static Map<Track, Vector3f> values(Map<String, Joint> pose) {
		Map<Track, Vector3f> values = new HashMap<>();
		pose.forEach((name, joint) -> put(values, name, joint));
		return values;
	}

	private static float off(Map<Track, Vector3f> wanted, Map<Track, Vector3f> now) {
		float most = 0;
		for (Map.Entry<Track, Vector3f> entry : wanted.entrySet()) {
			Vector3f off = new Vector3f(entry.getValue()).sub(now.get(entry.getKey())).absolute();
			most = Math.max(most, off.get(off.maxComponent()) / (entry.getKey().kind() == Kind.ROTATION ? MOST_TURNED : MOST_OFF));
		}
		return most;
	}
}
