package com.alexander.ucm.anim;

import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.CompileException;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class Animations {
	private static final String[] UNSUPPORTED = {"start_delay", "loop_delay", "anim_time_update", "blend_weight"};

	private enum Kind {
		ROTATION, POSITION, SCALE
	}

	public static Map<ResourceLocation, Animation> load(Map<ResourceLocation, JsonElement> files, List<LoadError> errors) {
		Map<ResourceLocation, Animation> animations = new HashMap<>();
		Map<ResourceLocation, ResourceLocation> fileOf = new HashMap<>();
		new TreeMap<>(files).forEach((file, json) -> {
			for (Animation animation : parse(file, json, errors)) {
				ResourceLocation other = fileOf.putIfAbsent(animation.id(), file);
				if (other == null) animations.put(animation.id(), animation);
				else errors.add(new LoadError(file, "animations", "animation " + animation.id() + " is already defined in " + other));
			}
		});
		return animations;
	}

	private static List<Animation> parse(ResourceLocation file, JsonElement json, List<LoadError> errors) {
		Where where = new Where(file, "animations");
		if (!(json instanceof JsonObject root) || !(root.get("animations") instanceof JsonObject list) || list.isEmpty()) {
			errors.add(new LoadError(where, "expected an object of animations, like a Blockbench \"Bedrock animation\" export"));
			return List.of();
		}
		List<Animation> animations = new ArrayList<>();
		for (Map.Entry<String, JsonElement> entry : list.entrySet()) {
			try {
				animations.add(animation(file, entry.getKey(), entry.getValue(), where.child(entry.getKey())));
			} catch (CompileException e) {
				errors.add(new LoadError(e.where(), e.getMessage()));
			}
		}
		return animations;
	}

	private static Animation animation(ResourceLocation file, String name, JsonElement json, Where where) {
		String path = name.startsWith("animation.") ? name.substring("animation.".length()) : name;
		ResourceLocation id = ResourceLocation.tryBuild(file.getNamespace(), path);
		if (id == null) throw new CompileException(where, "'" + path + "' isn't a valid animation id, use lowercase letters, numbers, dots and _");
		if (!(json instanceof JsonObject object)) throw new CompileException(where, "expected an animation object");
		for (String field : UNSUPPORTED) {
			if (object.has(field)) throw new CompileException(where.child(field), field + " isn't supported yet");
		}

		Animation.Loop loop = Animation.Loop.ONCE;
		JsonElement loopJson = object.get("loop");
		if (loopJson != null) {
			if (!(loopJson instanceof JsonPrimitive p)) throw new CompileException(where.child("loop"), "expected true, false or \"hold_on_last_frame\"");
			if (p.isBoolean()) loop = p.getAsBoolean() ? Animation.Loop.LOOP : Animation.Loop.ONCE;
			else if (p.isString() && p.getAsString().equals("hold_on_last_frame")) loop = Animation.Loop.HOLD;
			else throw new CompileException(where.child("loop"), "expected true, false or \"hold_on_last_frame\"");
		}
		boolean override = false;
		if (object.has("override_previous_animation")) {
			if (!(object.get("override_previous_animation") instanceof JsonPrimitive p) || !p.isBoolean()) {
				throw new CompileException(where.child("override_previous_animation"), "expected true or false");
			}
			override = p.getAsBoolean();
		}

		Map<String, Animation.Bone> bones = new HashMap<>();
		float lastKey = 0;
		JsonElement bonesJson = object.has("bones") ? object.get("bones") : new JsonObject();
		if (!(bonesJson instanceof JsonObject boneList)) throw new CompileException(where.child("bones"), "expected an object of bones");
		for (Map.Entry<String, JsonElement> bone : boneList.entrySet()) {
			Where at = where.child("bones").child(bone.getKey());
			if (!(bone.getValue() instanceof JsonObject channels)) throw new CompileException(at, "expected an object with rotation, position or scale");
			Animation.Channel rotation = channel(channels.get("rotation"), at.child("rotation"), Kind.ROTATION);
			Animation.Channel position = channel(channels.get("position"), at.child("position"), Kind.POSITION);
			Animation.Channel scale = channel(channels.get("scale"), at.child("scale"), Kind.SCALE);
			for (Animation.Channel channel : new Animation.Channel[] {rotation, position, scale}) {
				if (channel != null) lastKey = Math.max(lastKey, channel.lastTime());
			}
			bones.put(bone.getKey(), new Animation.Bone(rotation, position, scale));
		}
		float length = object.has("animation_length") ? number(object.get("animation_length"), where.child("animation_length")) : lastKey;
		if (length < 0) throw new CompileException(where.child("animation_length"), "can't be negative");
		return new Animation(id, length, loop, override, Map.copyOf(bones));
	}

	@Nullable
	private static Animation.Channel channel(JsonElement json, Where where, Kind kind) {
		if (json == null) return null;
		if (!(json instanceof JsonObject keys)) {
			float[] value = vector(json, where, kind);
			return new Animation.Channel(new float[] {0}, value, value, new byte[] {Animation.Channel.LINEAR});
		}
		if (keys.isEmpty()) throw new CompileException(where, "expected at least one keyframe");
		TreeMap<Float, String> sorted = new TreeMap<>();
		for (String key : keys.keySet()) {
			if (sorted.put(time(key, where.child(key)), key) != null) throw new CompileException(where.child(key), "two keyframes at the same time");
		}
		int n = sorted.size(), i = 0;
		float[] times = new float[n], pre = new float[n * 3], post = new float[n * 3];
		byte[] modes = new byte[n];
		for (Map.Entry<Float, String> entry : sorted.entrySet()) {
			Where at = where.child(entry.getValue());
			JsonElement value = keys.get(entry.getValue());
			times[i] = entry.getKey();
			float[] before, after;
			if (value instanceof JsonObject key) {
				for (String field : key.keySet()) {
					if (!field.equals("pre") && !field.equals("post") && !field.equals("lerp_mode")) throw new CompileException(at.child(field), "unknown keyframe field, use pre, post or lerp_mode");
				}
				if (!key.has("pre") && !key.has("post")) throw new CompileException(at, "a keyframe object needs pre or post");
				before = key.has("pre") ? vector(key.get("pre"), at.child("pre"), kind) : null;
				after = key.has("post") ? vector(key.get("post"), at.child("post"), kind) : before;
				if (before == null) before = after;
				modes[i] = key.has("lerp_mode") ? lerpMode(key.get("lerp_mode"), at.child("lerp_mode")) : Animation.Channel.LINEAR;
			} else {
				before = after = vector(value, at, kind);
			}
			System.arraycopy(before, 0, pre, i * 3, 3);
			System.arraycopy(after, 0, post, i * 3, 3);
			i++;
		}
		return new Animation.Channel(times, pre, post, modes);
	}

	private static float time(String key, Where where) {
		try {
			float time = Float.parseFloat(key);
			if (Float.isFinite(time) && time >= 0) return time;
		} catch (NumberFormatException ignored) {
		}
		throw new CompileException(where, "keyframe time '" + key + "' isn't a number of seconds");
	}

	private static byte lerpMode(JsonElement json, Where where) {
		String mode = json instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
		return switch (mode) {
			case "linear" -> Animation.Channel.LINEAR;
			case "catmullrom" -> Animation.Channel.CATMULLROM;
			case "step" -> Animation.Channel.STEP;
			default -> throw new CompileException(where, "unknown lerp_mode " + json + ", use linear, catmullrom or step");
		};
	}

	private static float[] vector(JsonElement json, Where where, Kind kind) {
		float x, y, z;
		if (json instanceof JsonArray array) {
			if (array.size() != 3) throw new CompileException(where, "expected [x, y, z]");
			x = number(array.get(0), where.index(0));
			y = number(array.get(1), where.index(1));
			z = number(array.get(2), where.index(2));
		} else if (kind == Kind.SCALE) {
			x = y = z = number(json, where);
		} else {
			number(json, where);
			throw new CompileException(where, "expected [x, y, z], a single number only works for scale");
		}
		return switch (kind) {
			case ROTATION -> new float[] {x * Mth.DEG_TO_RAD, y * Mth.DEG_TO_RAD, z * Mth.DEG_TO_RAD};
			case POSITION -> new float[] {x, -y, z};
			case SCALE -> new float[] {x, y, z};
		};
	}

	private static float number(JsonElement json, Where where) {
		if (!(json instanceof JsonPrimitive p) || p.isBoolean()) throw new CompileException(where, "expected a number");
		if (p.isNumber()) return p.getAsFloat();
		try {
			float value = Float.parseFloat(p.getAsString().trim());
			if (Float.isFinite(value)) return value;
		} catch (NumberFormatException ignored) {
		}
		throw new CompileException(where, "molang expressions aren't supported yet, got \"" + p.getAsString() + "\"");
	}

	private Animations() {
	}
}
