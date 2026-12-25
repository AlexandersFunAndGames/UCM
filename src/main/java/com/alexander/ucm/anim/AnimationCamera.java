package com.alexander.ucm.anim;

import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record AnimationCamera(float time, float roll, float yaw, float pitch, Easing easing) {
	static final Set<String> KEYS = Set.of("time", "roll", "yaw", "pitch", "easing");

	public static Map<ResourceLocation, List<AnimationCamera>> load(Map<ResourceLocation, JsonElement> files, Map<Where, Animation> spots) {
		return AnimationRows.load(files, spots, "camera", (animation, json, at, parser, errors) -> parse(animation, PlayRows.ready(json), at, parser, errors));
	}

	public static List<AnimationCamera> parse(Animation animation, JsonElement json, Where at, Parser parser, List<LoadError> errors) {
		int before = errors.size();
		Set<Float> times = new HashSet<>();
		List<AnimationCamera> keys = new ArrayList<>(AnimationRows.rows(json, at, KEYS, "{\"time\": 0.2, \"roll\": 5}", parser, errors,
			(object, index, where) -> {
			float time = AnimationRows.time(object, "time", animation, where, parser);
			if (!Float.isNaN(time) && !times.add(time)) parser.fail(where.child("time"), "there's already a key at that time");
			float roll = angle(object, "roll", where, parser), yaw = angle(object, "yaw", where, parser), pitch = angle(object, "pitch", where, parser);
			Easing easing = Easing.LINEAR;
			if (object.has("easing")) easing = object.get("easing") instanceof JsonPrimitive p && p.isString() ? Easing.byName(p.getAsString()) : null;
			if (easing == null || easing == Easing.STEP || easing == Easing.CATMULLROM)
				parser.fail(where.child("easing"), "expected an easing like \"easeOutQuad\"");
			return new AnimationCamera(time, roll, yaw, pitch, easing);
		}));
		if (errors.size() != before) return List.of();
		keys.sort(Comparator.comparing(AnimationCamera::time));
		return List.copyOf(keys);
	}

	private static float angle(JsonObject object, String key, Where where, Parser parser) {
		if (!object.has(key)) return 0;
		if (object.get(key) instanceof JsonPrimitive p && p.isNumber() && Math.abs(p.getAsFloat()) <= 360) return p.getAsFloat();
		parser.fail(where.child(key), "expected degrees, -360 to 360");
		return 0;
	}

	// x is pitch, y is yaw, z is roll
	public static Vector3f at(List<AnimationCamera> keys, float seconds) {
		Vector3f from = new Vector3f();
		float start = 0;
		// negative after a server clock rollback, then a 0 key divides by 0
		seconds = Math.max(0, seconds);
		for (AnimationCamera key : keys) {
			Vector3f to = new Vector3f(key.pitch, key.yaw, key.roll);
			if (seconds < key.time) return from.lerp(to, key.easing.apply((seconds - start) / (key.time - start), Float.NaN));
			from = to;
			start = key.time;
		}
		return from;
	}
}
