package com.alexander.ucm.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.anim.molang.MolangContext;
import com.google.common.base.CaseFormat;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class Clip extends Draft {
	public static final float SAME_TIME = 0.0005F;

	public record Track(String bone, Kind kind) {
	}

	private final String name;
	private Animation animation;
	private boolean version;

	public Clip(ResourceLocation file, String name, JsonObject json) {
		super(file, json);
		this.name = name;
		compile();
	}

	public String name() {
		return name;
	}

	public Clip copy(String as) {
		Clip copy = copy(file(), as);
		copy.version = true;
		return copy;
	}

	public Clip copy(ResourceLocation file, String as) {
		Clip copy = new Clip(file, as, json);
		copy.saved(JsonNull.INSTANCE);
		return copy;
	}

	public static Clip empty(ResourceLocation file, String name) {
		JsonObject json = new JsonObject();
		json.add("animation_length", number(1, 1));
		json.add("bones", new JsonObject());
		Clip made = new Clip(file, name, json);
		made.saved(JsonNull.INSTANCE);
		return made;
	}

	public boolean isVersion() {
		return version;
	}

	public boolean isNew() {
		return saved().isJsonNull();
	}

	public Animation animation() {
		return animation;
	}

	public List<Float> times(String bone, Kind kind) {
		JsonElement channel = channel(bone, kind);
		if (channel == null) return List.of();
		return isStatic(channel) ? List.of(0F) : List.copyOf(sorted(channel.getAsJsonObject()).keySet());
	}

	public float keyAt(String bone, Kind kind, float time) {
		for (float key : times(bone, kind)) {
			if (Math.abs(key - time) < SAME_TIME) return key;
		}
		return Float.NaN;
	}

	public boolean editable(String bone, Kind kind) {
		JsonElement channel = channel(bone, kind);
		return channel == null || !hasMolang(channel);
	}

	public float[] value(String bone, Kind kind, float time) {
		Animation.Bone keys = animation.bones().get(bone);
		Animation.Channel channel = keys == null ? null : kind.of(keys);
		float rest = kind == Kind.SCALE ? 1 : 0;
		if (channel == null || !editable(bone, kind)) return new float[] {rest, rest, rest};
		Vector3f out = new Vector3f();
		channel.sample(time, new MolangContext(), out);
		return new float[] {out.x / kind.factor(0), out.y / kind.factor(1), out.z / kind.factor(2)};
	}

	public boolean set(String bone, Kind kind, float time, float x, float y, float z) {
		if (!editable(bone, kind)) return false;
		JsonArray vector = new JsonArray();
		for (float value : new float[] {x, y, z}) vector.add(number(value, 3));
		edit(() -> {
			TreeMap<Float, JsonElement> keys = keys(bone, kind);
			float at = Float.isNaN(keyAt(bone, kind, time)) ? time : keyAt(bone, kind, time);
			if (keys.get(at) instanceof JsonObject key) {
				key.add(key.has("vector") ? "vector" : "post", vector);
			} else {
				keys.put(at, vector);
			}
			write(bone, kind, keys);
		});
		return true;
	}

	public boolean move(String bone, Kind kind, float from, float to) {
		float key = keyAt(bone, kind, from), other = keyAt(bone, kind, to);
		if (!editable(bone, kind) || Float.isNaN(key) || to < 0 || !Float.isNaN(other) && other != key) return false;
		edit(() -> {
			TreeMap<Float, JsonElement> keys = keys(bone, kind);
			keys.put(to, keys.remove(key));
			write(bone, kind, keys);
		});
		return true;
	}

	public boolean delete(String bone, Kind kind, float time) {
		float key = keyAt(bone, kind, time);
		if (!editable(bone, kind) || Float.isNaN(key)) return false;
		edit(() -> {
			TreeMap<Float, JsonElement> keys = keys(bone, kind);
			keys.remove(key);
			write(bone, kind, keys);
		});
		return true;
	}

	public Easing easing(String bone, Kind kind, float time) {
		float at = keyAt(bone, kind, time);
		if (Float.isNaN(at)) return Easing.LINEAR;
		TreeMap<Float, JsonElement> keys = keys(bone, kind);
		Easing own = keys.get(at) instanceof JsonObject key && key.has("easing") ? Easing.byName(key.get("easing").getAsString()) : Easing.LINEAR;
		if (own != Easing.LINEAR) return own;
		return keys.lowerKey(at) != null && (isSmooth(keys.get(at)) || isSmooth(keys.lowerEntry(at).getValue())) ? Easing.CATMULLROM : Easing.LINEAR;
	}

	public float easingArg(String bone, Kind kind, float time) {
		if (!(keys(bone, kind).get(keyAt(bone, kind, time)) instanceof JsonObject key) || !(key.get("easingArgs") instanceof JsonArray args) || args.isEmpty()) return Float.NaN;
		return args.get(0).getAsFloat();
	}

	public boolean jumps(String bone, Kind kind, float from, float to) {
		TreeMap<Float, JsonElement> keys = keys(bone, kind);
		Map.Entry<Float, JsonElement> before = keys.floorEntry(from + SAME_TIME), after = keys.ceilingEntry(to - SAME_TIME);
		if (before == null || after == null) return false;
		return isMode(before.getValue(), "step") || easing(bone, kind, after.getKey()) == Easing.STEP;
	}

	public boolean easing(String bone, Kind kind, float time, Easing easing) {
		float at = keyAt(bone, kind, time);
		if (!editable(bone, kind) || Float.isNaN(at)) return false;
		edit(() -> {
			TreeMap<Float, JsonElement> keys = keys(bone, kind);
			unsmooth(keys, at);
			JsonObject key = object(keys.get(at));
			key.remove("easing");
			key.remove("easingArgs");
			if (easing != Easing.LINEAR) key.addProperty("easing", name(easing));
			keys.put(at, key);
			write(bone, kind, keys);
		});
		return true;
	}

	private static void unsmooth(TreeMap<Float, JsonElement> keys, float at) {
		Float before = keys.lowerKey(at), after = keys.higherKey(at);
		if (isSmooth(keys.get(at)) && after != null) smoothIn(keys, after);
		if (before != null && isSmooth(keys.get(before))) {
			if (keys.lowerKey(before) != null) smoothIn(keys, before);
			keys.get(before).getAsJsonObject().remove("lerp_mode");
		}
		if (isSmooth(keys.get(at))) keys.get(at).getAsJsonObject().remove("lerp_mode");
	}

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

	public Map<Track, float[]> pose(float time) {
		Map<Track, float[]> pose = new LinkedHashMap<>();
		for (Track track : tracks()) {
			if (editable(track.bone, track.kind)) pose.put(track, value(track.bone, track.kind, time));
		}
		return pose;
	}

	public void paste(Map<Track, float[]> pose, float time) {
		Map<Track, float[]> all = new LinkedHashMap<>(pose);
		for (Track track : tracks()) {
			float rest = track.kind == Kind.SCALE ? 1 : 0;
			all.putIfAbsent(track, new float[] {rest, rest, rest});
		}
		grouped(() -> all.forEach((track, value) -> set(track.bone, track.kind, time, value[0], value[1], value[2])));
	}

	public void delete(List<Track> tracks, float time) {
		grouped(() -> tracks.forEach(track -> delete(track.bone, track.kind, time)));
	}

	public boolean move(List<Track> tracks, float from, float to) {
		for (Track track : tracks) {
			float other = keyAt(track.bone, track.kind, to);
			if (!Float.isNaN(other) && other != keyAt(track.bone, track.kind, from)) return false;
		}
		grouped(() -> tracks.forEach(track -> move(track.bone, track.kind, from, to)));
		return true;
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
			else json.remove("replaces_original");
		});
	}

	@Override
	protected void edit(Runnable change) {
		super.edit(() -> {
			if (!json.has("animation_length") && animation.length() > 0) json.add("animation_length", number(animation.length(), 4));
			change.run();
		});
	}

	@Override
	protected void compile() {
		animation = Animations.parse(file(), name, json);
		if (animation == null) throw new IllegalStateException(name + " in " + file() + " doesn't load");
	}

	@Nullable
	private JsonElement channel(String bone, Kind kind) {
		JsonObject bones = json.getAsJsonObject("bones");
		return bones == null || !bones.has(bone) ? null : bones.getAsJsonObject(bone).get(kind.key());
	}

	private TreeMap<Float, JsonElement> keys(String bone, Kind kind) {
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
		return json instanceof JsonPrimitive p && p.isString() && !Animations.isNumber(p.getAsString());
	}

	// GeckoLib's spelling
	public static String name(Easing easing) {
		return CaseFormat.UPPER_UNDERSCORE.to(CaseFormat.LOWER_CAMEL, easing.name());
	}

	public static String text(float value) {
		return number(value, 3).getAsString();
	}

	static JsonPrimitive number(float value, int digits) {
		BigDecimal rounded = new BigDecimal(Float.toString(value)).setScale(digits, RoundingMode.HALF_UP).stripTrailingZeros();
		return new JsonPrimitive(rounded.signum() == 0 ? BigDecimal.ZERO : new BigDecimal(rounded.toPlainString()));
	}
}
