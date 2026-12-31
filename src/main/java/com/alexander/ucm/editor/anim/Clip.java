package com.alexander.ucm.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.anim.molang.Molang;
import com.alexander.ucm.anim.molang.MolangContext;
import com.alexander.ucm.anim.molang.MolangException;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.script.Where;
import com.google.common.base.CaseFormat;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

// edits go into the json and leave unknown fields alone
public final class Clip extends Draft {
	public static final float SAME_TIME = 0.0005F;

	public record Track(String bone, Kind kind) {
	}

	public record Mirrored(List<Key> keys, int formulas) {
	}

	public record Key(Track track, float time) {
		public Key rounded() {
			return new Key(track, Clip.rounded(time));
		}
	}

	private final String name;
	private Animation animation;
	@Nullable
	private EditorFiles.Edit goal;
	@Nullable
	private Supplier<Entity> viewer;
	private Supplier<Map<String, Float>> values = Map::of;
	private Map<String, Float> tests = Map.of();
	private final Map<Track, TreeMap<Float, JsonElement>> parsed = new HashMap<>();

	public Clip(ResourceLocation file, String name, JsonObject json) {
		super(file, json);
		this.name = name;
		compile();
	}

	public String name() {
		return name;
	}

	public void playedBy(@Nullable EditorFiles.Edit goal) {
		this.goal = goal;
	}

	@Nullable
	public EditorFiles.Edit goal() {
		return goal;
	}

	@Override
	public boolean dirty() {
		return goal != null || super.dirty();
	}

	public Clip copy(ResourceLocation file, String as) {
		Clip copy = new Clip(file, as, json);
		copy.saved(JsonNull.INSTANCE);
		return copy;
	}

	public static Clip empty(ResourceLocation file, String name) {
		return empty(file, name, new JsonObject(), 1);
	}

	// mobs hold their arms up, so override that or keys add on top
	public static Clip emptyForMob(ResourceLocation file, String name) {
		JsonObject json = new JsonObject();
		json.addProperty("override_previous_animation", true);
		return empty(file, name, json, 1);
	}

	// plays instead of the mob's own walk or idle, keys add onto the bare stance
	public static Clip replacing(ResourceLocation file, String name, Animation.Original original, float length) {
		JsonObject of = new JsonObject();
		of.addProperty("file", original.file().toString());
		of.addProperty("animation", original.animation());
		JsonObject json = new JsonObject();
		json.addProperty("loop", true);
		json.add("copy_of", of);
		json.addProperty("replaces_original", true);
		if (original.animation().equals("idle")) json.addProperty("only_standing", true);
		return empty(file, name, json, length);
	}

	private static Clip empty(ResourceLocation file, String name, JsonObject json, float length) {
		json.add("animation_length", number(length, 4));
		json.add("bones", new JsonObject());
		Clip made = new Clip(file, name, json);
		made.saved(JsonNull.INSTANCE);
		return made;
	}

	public void viewer(@Nullable Supplier<Entity> viewer, Supplier<Map<String, Float>> values, Map<String, Float> tests) {
		this.viewer = viewer;
		this.values = values;
		this.tests = tests;
	}

	public Animation animation() {
		return animation;
	}

	public List<Float> times(String bone, Kind kind) {
		return List.copyOf(parsed(bone, kind).keySet());
	}

	public float keyAt(String bone, Kind kind, float time) {
		return near(parsed(bone, kind).keySet(), time);
	}

	private static float near(Iterable<Float> times, float time) {
		for (float key : times) {
			if (Math.abs(key - time) < SAME_TIME) return key;
		}
		return Float.NaN;
	}

	public List<Key> keys() {
		return tracks().stream().flatMap(track -> times(track.bone, track.kind).stream().map(time -> new Key(track, time))).toList();
	}

	public boolean hasFormula(String bone, Kind kind) {
		JsonElement channel = channel(bone, kind);
		return channel != null && hasMolang(channel);
	}

	public float[] value(String bone, Kind kind, float time) {
		Animation.Bone keys = animation.bones().get(bone);
		Animation.Channel channel = keys == null ? null : kind.of(keys);
		float rest = kind == Kind.SCALE ? 1 : 0;
		Entity entity = viewer == null ? null : viewer.get();
		// without an entity only tested queries can be read
		if (channel == null || entity == null && !channel.queries().allMatch(tests::containsKey)) return new float[] {rest, rest, rest};
		MolangContext context = new MolangContext();
		context.entity = entity;
		context.values = values.get();
		context.tests = tests;
		// match the preview clock, recorded poses use 0
		context.partialTick = animation.copyOf() != null && animation.copyOf().recorded() ? 0 : time * 20;
		Vector3f out = new Vector3f();
		channel.sample(time, context, out);
		return new float[] {out.x / kind.factor(0), out.y / kind.factor(1), out.z / kind.factor(2)};
	}

	// one value per time and axis for the curve view, NaN where a formula has no entity to read
	public float[][] curves(String bone, Kind kind, float[] times) {
		Animation.Bone keys = animation.bones().get(bone);
		Animation.Channel channel = keys == null ? null : kind.of(keys);
		float[][] curves = new float[3][times.length];
		if (channel == null) {
			for (float[] curve : curves) Arrays.fill(curve, kind == Kind.SCALE ? 1 : 0);
			return curves;
		}
		MolangContext context = new MolangContext();
		context.entity = viewer == null ? null : viewer.get();
		context.values = values.get();
		context.tests = new HashMap<>(tests);
		// the numbers on the other axes still have to come out
		boolean unknown = context.entity == null && !channel.queries().allMatch(tests::containsKey);
		if (unknown) channel.queries().forEach(query -> context.tests.putIfAbsent(query, 0F));
		Vector3f out = new Vector3f();
		for (int i = 0; i < times.length; i++) {
			context.partialTick = animation.copyOf() != null && animation.copyOf().recorded() ? 0 : times[i] * 20;
			channel.sample(times[i], context, out);
			for (int axis = 0; axis < 3; axis++) curves[axis][i] = out.get(axis) / kind.factor(axis);
		}
		for (int axis = 0; axis < 3; axis++) {
			if (unknown && hasFormula(bone, kind, axis)) Arrays.fill(curves[axis], Float.NaN);
		}
		return curves;
	}

	public boolean hasFormula(String bone, Kind kind, int axis) {
		for (JsonElement key : parsed(bone, kind).values()) {
			if (isFormula(axis(key, axis))) return true;
			if (key instanceof JsonObject sides && sides.has("pre") && isFormula(axis(sides.get("pre"), axis))) return true;
		}
		return false;
	}

	// the number a key has on this axis, NaN for a formula
	public float stored(Key key, int axis) {
		TreeMap<Float, JsonElement> keys = parsed(key.track.bone, key.track.kind);
		JsonElement value = axis(keys.get(near(keys.keySet(), key.time)), axis);
		return isFormula(value) ? Float.NaN : value.getAsFloat();
	}

	// moves one axis of the keys to these values, a jump keeps its height and formulas stay
	public void setAxis(Map<Key, Float> values, int axis) {
		change(List.copyOf(values.keySet()), (all, key) -> {
			float there = near(all.keySet(), key.time);
			JsonElement was = all.get(there), shown = axis(was, axis);
			if (!isFormula(shown)) all.put(there, shifted(was, axis, values.get(key) - shown.getAsFloat()));
		});
	}

	private static JsonElement shifted(JsonElement value, int axis, float by) {
		if (value instanceof JsonObject key) {
			JsonObject copy = key.deepCopy();
			for (String side : List.of("pre", "post", "vector")) if (copy.has(side)) copy.add(side, shifted(copy.get(side), axis, by));
			return copy;
		}
		JsonArray vector = new JsonArray();
		for (int i = 0; i < 3; i++) vector.add(axis(value, i));
		JsonElement was = vector.get(axis);
		if (!isFormula(was)) vector.set(axis, number(was.getAsFloat() + by, 3));
		return vector;
	}

	public boolean hasFormulas() {
		return tracks().stream().anyMatch(track -> hasFormula(track.bone, track.kind));
	}

	public LoopLength.Fit loopLength(List<Rows.Row> rows) {
		List<LoopLength.Formula> formulas = new ArrayList<>();
		float last = 0;
		for (Track track : tracks()) {
			for (Map.Entry<Float, JsonElement> key : parsed(track.bone, track.kind).entrySet()) {
				collectFormulas(key.getValue(), track, formulas);
				last = Math.max(last, key.getKey());
			}
		}
		for (Rows.Row row : rows) {
			switch (row.spot().kind()) {
				case HITBOXES, EVENTS, EFFECTS, MOVEMENT -> last = Math.max(last, row.to());
				default -> {
				}
			}
		}
		return LoopLength.of(file(), formulas, last);
	}

	private static void collectFormulas(JsonElement value, Track track, List<LoopLength.Formula> into) {
		if (value instanceof JsonArray array) array.forEach(axis -> collectFormulas(axis, track, into));
		else if (value instanceof JsonObject key) {
			for (String side : List.of("pre", "post", "vector")) if (key.has(side)) collectFormulas(key.get(side), track, into);
		} else if (isFormula(value)) into.add(new LoopLength.Formula(track.bone, track.kind, value.getAsString()));
	}

	public String[] formulas(String bone, Kind kind, float time) {
		String[] formulas = new String[3];
		TreeMap<Float, JsonElement> keys = parsed(bone, kind);
		JsonElement key = keys.get(near(keys.keySet(), time));
		if (key == null) return formulas;
		for (int i = 0; i < 3; i++) {
			if (isFormula(axis(key, i))) formulas[i] = axis(key, i).getAsString();
		}
		return formulas;
	}

	@Nullable
	public String type(String bone, Kind kind, float time, int axis, String text, Set<ResourceLocation> queries) {
		String typed = text.trim();
		boolean number = Animations.isNumber(typed);
		if (!number) {
			try {
				Molang.compile(typed, new Where(file(), name)).check(queries, animation.replaces());
			} catch (MolangException e) {
				return e.reason();
			}
		}
		float at = keyAt(bone, kind, time);
		JsonArray vector = vector(value(bone, kind, time));
		if (!Float.isNaN(at)) {
			JsonElement key = keys(bone, kind).get(at);
			for (int i = 0; i < 3; i++) vector.set(i, axis(key, i));
		}
		vector.set(axis, number ? number(Float.parseFloat(typed), 3) : new JsonPrimitive(typed));
		set(bone, kind, time, vector);
		return null;
	}

	public void set(String bone, Kind kind, float time, float x, float y, float z) {
		JsonArray vector = vector(x, y, z);
		if (hasFormula(bone, kind)) keepFormulas(bone, kind, time, vector);
		set(bone, kind, time, vector);
	}

	// drags send all three axes, unmoved formula axes stay formulas
	private void keepFormulas(String bone, Kind kind, float time, JsonArray vector) {
		float at = keyAt(bone, kind, time);
		if (Float.isNaN(at)) return;
		JsonElement key = keys(bone, kind).get(at);
		float[] now = value(bone, kind, time);
		// the preview handles round this much
		float slack = kind == Kind.SCALE ? 0.006F : 0.06F;
		for (int i = 0; i < 3; i++) {
			JsonElement was = axis(key, i);
			if (isFormula(was) && Math.abs(vector.get(i).getAsFloat() - now[i]) < slack) vector.set(i, was);
		}
	}

	// scale can be a single value, and some keys are wrapped in an object
	private static JsonElement axis(JsonElement value, int axis) {
		if (value instanceof JsonArray array) return array.get(axis);
		if (value instanceof JsonObject key) return axis(key.get(key.has("vector") ? "vector" : key.has("post") ? "post" : "pre"), axis);
		return value;
	}

	private static JsonArray vector(float... values) {
		JsonArray vector = new JsonArray();
		for (float value : values) vector.add(number(value, 3));
		return vector;
	}

	private void set(String bone, Kind kind, float time, JsonArray vector) {
		edit(() -> {
			TreeMap<Float, JsonElement> keys = keys(bone, kind);
			float at = Float.isNaN(keyAt(bone, kind, time)) ? time : keyAt(bone, kind, time);
			put(keys, at, vector);
			write(bone, kind, keys);
		});
	}

	// every edit reparses the animation, so many keys go in one
	public void set(Map<Key, Vector3f> values) {
		change(List.copyOf(values.keySet()), (all, key) -> {
			float there = near(all.keySet(), key.time);
			Vector3f value = values.get(key);
			put(all, Float.isNaN(there) ? key.time : there, vector(value.x, value.y, value.z));
		});
	}

	private static void put(TreeMap<Float, JsonElement> keys, float at, JsonArray vector) {
		if (keys.get(at) instanceof JsonObject key) key.add(key.has("vector") ? "vector" : "post", vector);
		else keys.put(at, vector);
	}

	// writes each channel once, so hundreds of keys stay fast
	private void change(List<Key> keys, BiConsumer<TreeMap<Float, JsonElement>, Key> change) {
		Map<Track, List<Key>> tracks = keys.stream().sorted(Comparator.comparing(Key::time)).collect(Collectors.groupingBy(Key::track));
		if (tracks.isEmpty()) return;
		edit(() -> tracks.forEach((track, picked) -> {
			TreeMap<Float, JsonElement> all = keys(track.bone, track.kind);
			picked.forEach(key -> change.accept(all, key));
			write(track.bone, track.kind, all);
		}));
	}

	public void reset(List<Key> keys) {
		change(keys, (all, at) -> {
			float rest = at.track.kind == Kind.SCALE ? 1 : 0;
			JsonObject key = object(all.get(at.time));
			for (String side : List.of("pre", "post", "vector")) if (key.has(side)) key.add(side, vector(rest, rest, rest));
			all.put(at.time, key);
		});
	}

	public void delete(List<Key> keys) {
		change(keys, (all, key) -> all.remove(key.time));
	}

	// empty when an unmoved key is in the way, nothing moves
	public List<Key> move(List<Key> keys, List<Float> to) {
		Map<Track, TreeMap<Float, JsonElement>> tracks = new HashMap<>();
		List<JsonElement> values = new ArrayList<>();
		// remove all first, one can land where another was
		for (Key key : keys) {
			JsonElement value = tracks.computeIfAbsent(key.track, track -> keys(track.bone, track.kind)).remove(key.time);
			if (value == null) return List.of();
			values.add(value);
		}
		List<Key> moved = new ArrayList<>();
		for (int i = 0; i < keys.size(); i++) {
			Track track = keys.get(i).track;
			float time = rounded(to.get(i));
			if (time < 0 || !Float.isNaN(near(tracks.get(track).keySet(), time))) return List.of();
			tracks.get(track).put(time, values.get(i));
			moved.add(new Key(track, time));
		}
		edit(() -> tracks.forEach((track, all) -> write(track.bone, track.kind, all)));
		return moved;
	}

	// NaN when nothing is close enough
	public static float stick(float time, float within, Collection<Float> targets) {
		float found = Float.NaN;
		for (float target : targets) {
			if (Math.abs(target - time) <= within) {
				found = target;
				within = Math.abs(target - time);
			}
		}
		return found;
	}

	public float neighbor(float time, boolean forward) {
		Stream<Float> times = keys().stream().map(Key::time).filter(key -> forward ? key > time + SAME_TIME : key < time - SAME_TIME);
		return (forward ? times.min(Float::compare) : times.max(Float::compare)).orElse(Float.NaN);
	}

	public static String partner(String bone, Collection<String> bones) {
		for (List<String> pair : List.of(List.of("left", "right"), List.of("Left", "Right"), List.of("LEFT", "RIGHT"))) {
			String other = bone.contains(pair.get(0)) ? bone.replace(pair.get(0), pair.get(1)) : bone.replace(pair.get(1), pair.get(0));
			if (!other.equals(bone) && bones.contains(other)) return other;
		}
		return bone;
	}

	public Mirrored mirror(List<Key> picked, Collection<String> bones) {
		Set<Key> all = new LinkedHashSet<>(picked);
		// the other side's key at that time swaps over too, nothing gets overwritten
		for (Key key : picked) {
			Track other = new Track(partner(key.track.bone, bones), key.track.kind);
			float there = near(parsed(other.bone, other.kind).keySet(), key.time);
			if (!Float.isNaN(there)) all.add(new Key(other, there));
		}
		Map<Track, TreeMap<Float, JsonElement>> tracks = new LinkedHashMap<>();
		Map<Key, JsonObject> values = new LinkedHashMap<>();
		int[] formulas = {0};
		for (Key key : all) {
			JsonElement value = tracks.computeIfAbsent(key.track, track -> keys(track.bone, track.kind)).remove(key.time);
			if (value == null) continue;
			Track other = new Track(partner(key.track.bone, bones), key.track.kind);
			values.put(new Key(other, key.time), mirrored(wholeKey(key.track, key.time, value), key.track.kind, formulas).getAsJsonObject());
		}
		values.forEach((key, value) -> put(tracks.computeIfAbsent(key.track, track -> keys(track.bone, track.kind)), key.time, value));
		edit(() -> tracks.forEach((track, keys) -> write(track.bone, track.kind, keys)));
		return new Mirrored(List.copyOf(values.keySet()), formulas[0]);
	}

	public int mirrorPose(float time, Collection<String> bones, Set<String> stays) {
		Map<Track, JsonElement> mirrored = new LinkedHashMap<>();
		int[] formulas = {0};
		pose(time).forEach((track, value) -> {
			if (stays.contains(track.bone)) mirrored.put(track, value);
			else mirrored.put(new Track(partner(track.bone, bones), track.kind), mirrored(value, track.kind, formulas));
		});
		paste(mirrored, time);
		return formulas[0];
	}

	// across the body, x of positions and y and z of rotations turn around
	private static JsonElement mirrored(JsonElement value, Kind kind, int[] formulas) {
		if (kind == Kind.SCALE) return value;
		if (value instanceof JsonObject key) {
			JsonObject copy = key.deepCopy();
			for (String side : List.of("pre", "post", "vector")) if (copy.has(side)) copy.add(side, mirrored(copy.get(side), kind, formulas));
			return copy;
		}
		JsonArray vector = new JsonArray();
		for (int i = 0; i < 3; i++) {
			boolean flips = kind == Kind.ROTATION ? i > 0 : i == 0;
			vector.add(flips ? negated(axis(value, i), formulas) : axis(value, i));
		}
		return vector;
	}

	private static JsonElement negated(JsonElement value, int[] formulas) {
		String text = value.getAsString().trim();
		if (Animations.isNumber(text)) return new JsonPrimitive(new BigDecimal(text).negate());
		// only a single expression fits in brackets
		if (text.contains(";") || text.contains("return")) {
			formulas[0]++;
			return value;
		}
		return new JsonPrimitive(isNegated(text) ? text.substring(2, text.length() - 1) : "-(" + text + ")");
	}

	private static boolean isNegated(String text) {
		if (!text.startsWith("-(") || !text.endsWith(")")) return false;
		int depth = 0;
		for (int i = 1; i < text.length() - 1; i++) {
			if (text.charAt(i) == '(') depth++;
			else if (text.charAt(i) == ')' && --depth == 0) return false;
		}
		return true;
	}

	// copied times are relative to the first key
	public Map<Key, JsonObject> copyKeys(List<Key> keys) {
		float first = keys.stream().map(Key::time).min(Comparator.naturalOrder()).orElse(0F);
		Map<Key, JsonObject> copied = new LinkedHashMap<>();
		for (Key key : keys) {
			JsonElement value = keys(key.track.bone, key.track.kind).get(key.time);
			copied.put(new Key(key.track, key.time - first), wholeKey(key.track, key.time, value));
		}
		return copied;
	}

	// keys of a single bone go onto the picked one
	public static Map<Key, JsonObject> retargeted(Map<Key, JsonObject> copied, @Nullable String bone) {
		if (bone == null || copied.keySet().stream().map(key -> key.track.bone).distinct().count() != 1) return copied;
		return copied.entrySet().stream()
			.collect(Collectors.toMap(entry -> new Key(new Track(bone, entry.getKey().track.kind), entry.getKey().time), Map.Entry::getValue));
	}

	// copies go between mobs, and a bone the model lacks hides the animation from that mob
	public <K, V> Map<K, V> fitting(Map<K, V> copied, Function<K, String> boneOf, Collection<String> bones, Set<String> leftOut) {
		Map<K, V> fitting = new LinkedHashMap<>();
		copied.forEach((key, value) -> {
			String bone = boneOf.apply(key);
			if (bones.contains(bone) || animation.bones().containsKey(bone)) fitting.put(key, value);
			else leftOut.add(bone);
		});
		return fitting;
	}

	public List<Key> pasteKeys(Map<Key, JsonObject> copied, @Nullable String bone, float time) {
		Map<Key, JsonObject> from = retargeted(copied, bone);
		List<Key> fits = from.keySet().stream().sorted(Comparator.comparing(Key::time)).toList(), pasted = new ArrayList<>();
		if (fits.isEmpty()) return fits;
		edit(() -> {
			Map<Track, TreeMap<Float, JsonElement>> tracks = new LinkedHashMap<>();
			for (Key key : fits) {
				TreeMap<Float, JsonElement> all = tracks.computeIfAbsent(key.track, track -> keys(track.bone, track.kind));
				pasted.add(new Key(key.track, put(all, rounded(time + key.time), from.get(key))));
			}
			tracks.forEach((track, all) -> write(track.bone, track.kind, all));
			if (pasted.getLast().time > animation.length()) json.add("animation_length", number(pasted.getLast().time, 4));
		});
		return pasted;
	}

	public Easing easing(String bone, Kind kind, float time) {
		float at = keyAt(bone, kind, time);
		if (Float.isNaN(at)) return Easing.LINEAR;
		TreeMap<Float, JsonElement> keys = parsed(bone, kind);
		Easing own = keys.get(at) instanceof JsonObject key && key.has("easing") ? Easing.byName(key.get("easing").getAsString()) : Easing.LINEAR;
		if (own != Easing.LINEAR) return own;
		return keys.lowerKey(at) != null && (isSmooth(keys.get(at)) || isSmooth(keys.lowerEntry(at).getValue())) ? Easing.CATMULLROM : Easing.LINEAR;
	}

	public float easingArg(String bone, Kind kind, float time) {
		JsonElement value = parsed(bone, kind).get(keyAt(bone, kind, time));
		if (!(value instanceof JsonObject key) || !(key.get("easingArgs") instanceof JsonArray args) || args.isEmpty()) return Float.NaN;
		return args.get(0).getAsFloat();
	}

	public boolean jumps(String bone, Kind kind, float from, float to) {
		TreeMap<Float, JsonElement> keys = parsed(bone, kind);
		Map.Entry<Float, JsonElement> before = keys.floorEntry(from + SAME_TIME), after = keys.ceilingEntry(to - SAME_TIME);
		if (before == null || after == null) return false;
		return isMode(before.getValue(), "step") || easing(bone, kind, after.getKey()) == Easing.STEP;
	}

	public boolean holds(String bone, Kind kind, float time) {
		return isMode(parsed(bone, kind).get(keyAt(bone, kind, time)), "step");
	}

	public boolean easing(String bone, Kind kind, float time, Easing easing) {
		float at = keyAt(bone, kind, time);
		if (Float.isNaN(at)) return false;
		easing(List.of(new Key(new Track(bone, kind), at)), easing);
		return true;
	}

	public void easing(List<Key> keys, Easing easing) {
		change(keys, (all, at) -> {
			unsmooth(all, at.time);
			JsonObject key = object(all.get(at.time));
			key.remove("easing");
			key.remove("easingArgs");
			if (easing != Easing.LINEAR) key.addProperty("easing", name(easing));
			all.put(at.time, key);
		});
	}

	// lerp_mode smooths both sides but easing only the way in
	private static void unsmooth(TreeMap<Float, JsonElement> keys, float at) {
		Float before = keys.lowerKey(at), after = keys.higherKey(at);
		if (isSmooth(keys.get(at)) && after != null) smoothIn(keys, after);
		if (before != null && isSmooth(keys.get(before))) {
			if (keys.lowerKey(before) != null) smoothIn(keys, before);
			keys.get(before).getAsJsonObject().remove("lerp_mode");
		}
		if (isSmooth(keys.get(at))) keys.get(at).getAsJsonObject().remove("lerp_mode");
	}

	// a key can't have both, its own easing wins
	private static void smoothIn(TreeMap<Float, JsonElement> keys, float at) {
		JsonObject key = object(keys.get(at));
		if (key.has("easing") && Easing.byName(key.get("easing").getAsString()) != Easing.LINEAR) return;
		key.addProperty("easing", name(Easing.CATMULLROM));
		keys.put(at, key);
	}

	private static JsonObject object(JsonElement value) {
		if (value instanceof JsonObject key) return key;
		JsonObject key = new JsonObject();
		key.add("vector", value);
		return key;
	}

	public List<Track> tracks() {
		List<Track> tracks = new ArrayList<>();
		animation.bones().forEach((bone, channels) -> {
			for (Kind kind : Kind.values()) {
				if (kind.of(channels) != null) tracks.add(new Track(bone, kind));
			}
		});
		return tracks;
	}

	public Map<Track, JsonElement> pose(float time) {
		Map<Track, JsonElement> pose = new LinkedHashMap<>();
		for (Track track : tracks()) {
			JsonElement key = parsed(track.bone, track.kind).get(keyAt(track.bone, track.kind, time));
			pose.put(track, key == null ? vector(value(track.bone, track.kind, time)) : wholeKey(track, time, key));
		}
		return pose;
	}

	private JsonObject wholeKey(Track track, float time, JsonElement key) {
		JsonObject whole = object(key.deepCopy());
		// can be smooth only through the previous key, which isn't copied
		if (!isSmooth(whole) && easing(track.bone, track.kind, time) == Easing.CATMULLROM) whole.addProperty("easing", name(Easing.CATMULLROM));
		return whole;
	}

	public void paste(Map<Track, JsonElement> pose, float time) {
		Map<Track, JsonElement> all = new LinkedHashMap<>(pose);
		for (Track track : tracks()) {
			float rest = track.kind == Kind.SCALE ? 1 : 0;
			all.putIfAbsent(track, vector(rest, rest, rest));
		}
		grouped(() -> all.forEach((track, key) -> {
			if (key instanceof JsonObject whole) replace(track, time, whole);
			else set(track.bone, track.kind, time, key.getAsJsonArray());
		}));
	}

	private void replace(Track track, float time, JsonObject key) {
		edit(() -> {
			TreeMap<Float, JsonElement> keys = keys(track.bone, track.kind);
			put(keys, time, key);
			write(track.bone, track.kind, keys);
		});
	}

	private static float put(TreeMap<Float, JsonElement> keys, float time, JsonObject key) {
		float there = near(keys.keySet(), time), at = Float.isNaN(there) ? time : there;
		keys.putIfAbsent(at, new JsonArray());
		if (!isSmooth(key)) unsmooth(keys, at);
		keys.put(at, key.deepCopy());
		return at;
	}

	public void length(float seconds) {
		edit(() -> json.add("animation_length", number(seconds, 4)));
	}

	public void loop(Animation.Loop loop) {
		edit(() -> {
			switch (loop) {
				case ONCE -> json.remove("loop");
				case LOOP -> json.addProperty("loop", true);
				case HOLD -> json.addProperty("loop", "hold_on_last_frame");
			}
		});
	}

	public void replaces(boolean on) {
		edit(() -> {
			if (on) json.addProperty("replaces_original", true);
			else {
				json.remove("replaces_original");
				json.remove("state");
			}
		});
	}

	public void state(@Nullable ResourceLocation state) {
		edit(() -> {
			if (state == null) json.remove("state");
			else json.addProperty("state", state.toString());
		});
	}

	public void override(boolean on) {
		edit(() -> {
			if (on) json.addProperty("override_previous_animation", true);
			else json.remove("override_previous_animation");
		});
	}

	@Override
	protected void edit(Runnable change) {
		super.edit(() -> {
			// moving the last key would change the length, so write it down first
			if (!json.has("animation_length") && animation.length() > 0) json.add("animation_length", number(animation.length(), 4));
			change.run();
		});
	}

	@Override
	protected void compile() {
		parsed.clear();
		animation = Animations.parse(file(), name, json);
		if (animation == null) throw new IllegalStateException(name + " in " + file() + " doesn't load");
	}

	@Nullable
	private JsonElement channel(String bone, Kind kind) {
		JsonObject bones = json.getAsJsonObject("bones");
		return bones == null || !bones.has(bone) ? null : bones.getAsJsonObject(bone).get(kind.key());
	}

	// a copy to change and write back
	private TreeMap<Float, JsonElement> keys(String bone, Kind kind) {
		return new TreeMap<>(parsed(bone, kind));
	}

	// the editor reads these every frame, so only parse after a change
	private TreeMap<Float, JsonElement> parsed(String bone, Kind kind) {
		return parsed.computeIfAbsent(new Track(bone, kind), track -> parse(track.bone, track.kind));
	}

	private TreeMap<Float, JsonElement> parse(String bone, Kind kind) {
		JsonElement channel = channel(bone, kind);
		if (channel == null) return new TreeMap<>();
		if (!isStatic(channel)) return sorted(channel.getAsJsonObject());
		TreeMap<Float, JsonElement> keys = new TreeMap<>();
		keys.put(0F, channel);
		return keys;
	}

	private static TreeMap<Float, JsonElement> sorted(JsonObject channel) {
		TreeMap<Float, JsonElement> keys = new TreeMap<>();
		channel.entrySet().forEach(key -> keys.put(Float.parseFloat(key.getKey()), key.getValue()));
		return keys;
	}

	private void write(String bone, Kind kind, TreeMap<Float, JsonElement> keys) {
		parsed.remove(new Track(bone, kind));
		if (!json.has("bones")) json.add("bones", new JsonObject());
		JsonObject bones = json.getAsJsonObject("bones");
		if (!bones.has(bone)) bones.add(bone, new JsonObject());
		JsonObject channels = bones.getAsJsonObject(bone);
		if (keys.isEmpty()) {
			channels.remove(kind.key());
			if (channels.isEmpty()) bones.remove(bone);
			return;
		}
		JsonObject channel = new JsonObject();
		for (Map.Entry<Float, JsonElement> key : keys.entrySet()) channel.add(number(key.getKey(), 4).getAsString(), key.getValue());
		channels.add(kind.key(), channel);
	}

	private static boolean isStatic(JsonElement channel) {
		return !(channel instanceof JsonObject object) || object.has("vector");
	}

	private static boolean isSmooth(JsonElement value) {
		return isMode(value, "catmullrom");
	}

	private static boolean isMode(JsonElement value, String mode) {
		return value instanceof JsonObject key && key.has("lerp_mode") && key.get("lerp_mode").getAsString().equals(mode);
	}

	private static boolean hasMolang(JsonElement json) {
		if (json instanceof JsonArray array) {
			for (JsonElement value : array) {
				if (hasMolang(value)) return true;
			}
			return false;
		}
		if (json instanceof JsonObject object) {
			List<String> fields = new ArrayList<>(object.keySet());
			fields.removeAll(List.of("lerp_mode", "easing", "easingArgs"));
			return fields.stream().anyMatch(field -> hasMolang(object.get(field)));
		}
		return isFormula(json);
	}

	private static boolean isFormula(JsonElement json) {
		return json instanceof JsonPrimitive p && p.isString() && !Animations.isNumber(p.getAsString());
	}

	// GeckoLib's spelling
	public static String name(Easing easing) {
		return CaseFormat.UPPER_UNDERSCORE.to(CaseFormat.LOWER_CAMEL, easing.name());
	}

	public static String text(float value) {
		return number(value, 3).getAsString();
	}

	static float rounded(float time) {
		return Float.parseFloat(number(time, 4).getAsString());
	}

	public static JsonPrimitive number(float value, int digits) {
		BigDecimal rounded = new BigDecimal(Float.toString(value)).setScale(digits, RoundingMode.HALF_UP).stripTrailingZeros();
		return new JsonPrimitive(rounded.signum() == 0 ? BigDecimal.ZERO : new BigDecimal(rounded.toPlainString()));
	}
}
