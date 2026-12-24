package com.alexander.ucm.anim;

import com.alexander.ucm.editor.EditorFiles;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AnimationImport {
	private static final String[] AXES = {"x", "y", "z"};
	private static final int MAX_STEPS = 2400, MAX_BAKED = 100_000, MAX_DEPTH = 32;

	public record Result(@Nullable JsonObject file, List<Component> leftOut, @Nullable Component error) {
	}

	private final Set<Component> leftOut = new LinkedHashSet<>();
	private final Set<String> paths = new HashSet<>();
	// 5.0+ projects flip x and y rotation and x position from bedrock
	private boolean turned;
	private int baked;
	@Nullable
	private Component refused;

	public static Result convert(String text) {
		try {
			if (JsonParser.parseString(text) instanceof JsonObject root) {
				AnimationImport in = new AnimationImport();
				JsonObject file = null;
				if (root.get("animations") instanceof JsonArray list && !list.isEmpty()) file = in.project(root.getAsJsonObject("meta"), list);
				else if (root.get("animations") instanceof JsonObject list && !list.isEmpty()) file = in.bedrock(root, list);
				if (in.refused == null && file != null && deeper(file, MAX_DEPTH)) in.refused = Component.translatable("ucm.import.too_deep");
				if (in.refused != null) return new Result(null, List.of(), in.refused);
				if (file != null) return new Result(file, List.copyOf(in.leftOut), null);
			}
		} catch (RuntimeException e) {
		}
		return new Result(null, List.of(), Component.translatable("ucm.import.not_animation"));
	}

	private static boolean deeper(JsonElement json, int left) {
		if (json.isJsonPrimitive() || json.isJsonNull()) return false;
		if (left == 0) return true;
		Iterable<JsonElement> children = json instanceof JsonObject object ? object.asMap().values() : json.getAsJsonArray();
		for (JsonElement child : children) {
			if (deeper(child, left - 1)) return true;
		}
		return false;
	}

	private JsonObject bedrock(JsonObject root, JsonObject list) {
		JsonObject animations = new JsonObject();
		for (Map.Entry<String, JsonElement> entry : list.entrySet()) {
			JsonObject animation = entry.getValue().getAsJsonObject();
			for (String field : Animations.UNSUPPORTED) {
				if (animation.remove(field) != null) leaveOut(field, entry.getKey());
			}
			for (String effects : List.of("sound_effects", "particle_effects", "timeline")) {
				if (animation.remove(effects) != null) leaveOut(effects.replace("_effects", ""), entry.getKey());
			}
			if (animation.get("bones") instanceof JsonObject bones) {
				for (Map.Entry<String, JsonElement> bone : bones.entrySet()) {
					if (bone.getValue() instanceof JsonObject channels && channels.remove("relative_to") != null)
						leaveOut("global", entry.getKey(), bone.getKey());
				}
			}
			animations.add(name(entry.getKey()), animation);
		}
		root.add("animations", animations);
		return root;
	}

	private JsonObject project(JsonObject meta, JsonArray list) {
		turned = meta.has("format_version") && Integer.parseInt(meta.get("format_version").getAsString().split("\\.")[0]) >= 5;
		JsonObject animations = new JsonObject();
		for (JsonElement element : list) {
			JsonObject animation = element.getAsJsonObject();
			animations.add(name(animation.get("name").getAsString()), animation(animation));
		}
		JsonObject file = new JsonObject();
		file.addProperty("format_version", "1.8.0");
		file.add("animations", animations);
		return file;
	}

	private String name(String name) {
		String path = Animations.path(name);
		String prefix = name.substring(0, name.length() - path.length());
		if (!ResourceLocation.isValidPath(path)) path = EditorFiles.name(path);
		if (path.isEmpty()) path = "animation";
		String unique = path;
		for (int i = 2; !paths.add(unique); i++) unique = path + "_" + i;
		return prefix + unique;
	}

	private JsonObject animation(JsonObject animation) {
		String name = animation.get("name").getAsString();
		JsonObject json = new JsonObject();
		String loop = animation.has("loop") ? animation.get("loop").getAsString() : "once";
		if (loop.equals("loop")) json.addProperty("loop", true);
		else if (loop.equals("hold")) json.addProperty("loop", "hold_on_last_frame");
		if (animation.has("override") && animation.get("override").getAsBoolean()) json.addProperty("override_previous_animation", true);
		if (animation.has("length") && animation.get("length").getAsFloat() > 0) json.add("animation_length", animation.get("length"));
		for (String field : Animations.UNSUPPORTED) {
			if (animation.has(field) && !animation.get(field).getAsString().isBlank()) leaveOut(field, name);
		}
		int rate = animation.has("snapping") ? Math.max(animation.get("snapping").getAsInt(), 24) : 24;

		JsonObject bones = new JsonObject();
		JsonObject animators = animation.has("animators") ? animation.getAsJsonObject("animators") : new JsonObject();
		for (Map.Entry<String, JsonElement> entry : animators.entrySet()) {
			JsonObject animator = entry.getValue().getAsJsonObject();
			JsonArray keyframes = animator.has("keyframes") ? animator.getAsJsonArray("keyframes") : new JsonArray();
			if (keyframes.isEmpty()) continue;
			String type = animator.has("type") ? animator.get("type").getAsString() : "bone";
			if (type.equals("effect")) {
				for (JsonElement keyframe : keyframes) leaveOut(keyframe.getAsJsonObject().get("channel").getAsString(), name);
				continue;
			}
			String bone = animator.get("name").getAsString();
			if (!type.equals("bone")) {
				leaveOut("animator", name, bone);
				continue;
			}
			if (animator.has("rotation_global") && animator.get("rotation_global").getAsBoolean()) leaveOut("global", name, bone);
			JsonObject channels = new JsonObject();
			for (Animations.Kind kind : Animations.Kind.values()) {
				List<JsonObject> keys = keyframes.asList().stream().map(JsonElement::getAsJsonObject)
					.filter(key -> key.get("channel").getAsString().equals(kind.key()))
					.sorted(Comparator.comparingDouble(key -> key.get("time").getAsDouble()))
					.toList();
				if (!keys.isEmpty()) channels.add(kind.key(), channel(keys, kind, rate, name, bone));
			}
			bones.add(bone, channels);
		}
		json.add("bones", bones);
		return json;
	}

	private JsonObject channel(List<JsonObject> keys, Animations.Kind kind, int rate, String animation, String bone) {
		JsonObject channel = new JsonObject();
		for (int i = 0; i < keys.size(); i++) {
			JsonObject key = keys.get(i);
			channel.add(time(key.get("time").getAsDouble()), keyframe(key, kind, animation, bone));
			if (i + 1 < keys.size() && curved(key, keys.get(i + 1))) bake(channel, key, keys.get(i + 1), kind, rate, animation, bone);
		}
		return channel;
	}

	private JsonElement keyframe(JsonObject key, Animations.Kind kind, String animation, String bone) {
		JsonArray points = key.getAsJsonArray("data_points");
		JsonArray pre = vector(points.get(0), kind);
		JsonArray post = points.size() > 1 ? vector(points.get(1), kind) : null;
		String mode = mode(key);
		String easing = easing(key);
		if (easing != null && Easing.byName(easing) == null) {
			leaveOut("easing", animation, easing, bone);
			easing = null;
		}
		boolean smooth = mode.equals("catmullrom") || mode.equals("step");
		if (post == null && !smooth && easing == null) return pre;
		JsonObject json = new JsonObject();
		if (post == null) {
			json.add(smooth ? "post" : "vector", pre);
		} else {
			json.add("pre", pre);
			json.add("post", post);
		}
		if (smooth) json.addProperty("lerp_mode", mode);
		if (easing != null) {
			json.addProperty("easing", easing);
			if (key.has("easingArgs")) json.add("easingArgs", key.get("easingArgs"));
		}
		return json;
	}

	private static String mode(JsonObject key) {
		return key.has("interpolation") ? key.get("interpolation").getAsString() : "linear";
	}

	@Nullable
	private static String easing(JsonObject key) {
		String easing = key.has("easing") ? key.get("easing").getAsString() : "linear";
		return easing.equals("linear") ? null : easing;
	}

	// blockbench's precedence, step and smooth win over bezier
	private static boolean curved(JsonObject from, JsonObject to) {
		String before = mode(from), after = mode(to);
		if (before.equals("step") || before.equals("catmullrom") || after.equals("catmullrom") || easing(to) != null) return false;
		return before.equals("bezier") || after.equals("bezier");
	}

	private void bake(JsonObject channel, JsonObject from, JsonObject to, Animations.Kind kind, int rate, String animation, String bone) {
		JsonArray points = from.getAsJsonArray("data_points");
		JsonArray start = vector(points.get(points.size() - 1), kind);
		JsonArray end = vector(to.getAsJsonArray("data_points").get(0), kind);
		for (int axis = 0; axis < 3; axis++) {
			if (!start.get(axis).equals(end.get(axis))
				&& !(start.get(axis).getAsJsonPrimitive().isNumber() && end.get(axis).getAsJsonPrimitive().isNumber())) {
				leaveOut("curve", animation, bone);
				return;
			}
		}
		double t0 = from.get("time").getAsDouble(), t1 = to.get("time").getAsDouble(), gap = t1 - t0;
		double grid = Math.ceil(gap * rate - 0.001);
		if (grid > MAX_STEPS) refused = Component.translatable("ucm.import.too_long", animation, bone);
		if (refused != null) return;
		int steps = Math.max((int) grid, 1);
		double[][] values = new double[steps + 1][3];
		for (int axis = 0; axis < 3; axis++) {
			if (!start.get(axis).getAsJsonPrimitive().isNumber()) continue;
			double x1 = t0 + Mth.clamp(handle(from, "bezier_right_time", axis, 0.1), 0, gap);
			double x2 = t1 + Mth.clamp(handle(to, "bezier_left_time", axis, -0.1), -gap, 0);
			double a = start.get(axis).getAsDouble(), b = end.get(axis).getAsDouble();
			double sign = turns(kind, axis) ? -1 : 1;
			double y1 = a + sign * handle(from, "bezier_right_value", axis, 0), y2 = b + sign * handle(to, "bezier_left_value", axis, 0);
			values[0][axis] = a;
			values[steps][axis] = b;
			for (int step = 1; step < steps; step++) {
				double time = t0 + gap * step / steps, low = 0, high = 1;
				for (int i = 0; i < 30; i++) {
					double mid = (low + high) / 2;
					if (bezier(t0, x1, x2, t1, mid) < time) low = mid;
					else high = mid;
				}
				values[step][axis] = bezier(a, y1, y2, b, low);
			}
		}
		double tolerance = switch (kind) {
			case ROTATION -> 0.1;
			case POSITION -> 0.01;
			case SCALE -> 0.005;
		};
		int kept = 0;
		for (int step = 1; step < steps; step++) {
			if (straight(values, kept, step + 1, tolerance)) continue;
			kept = step;
			JsonArray value = new JsonArray();
			for (int axis = 0; axis < 3; axis++) {
				if (start.get(axis).getAsJsonPrimitive().isNumber()) value.add(number(values[step][axis]));
				else value.add(start.get(axis));
			}
			channel.add(time(t0 + gap * step / steps), value);
			if (++baked > MAX_BAKED) refused = Component.translatable("ucm.import.too_many_keys");
		}
	}

	private static boolean straight(double[][] values, int from, int to, double tolerance) {
		for (int i = from + 1; i < to; i++) {
			for (int axis = 0; axis < 3; axis++) {
				double line = Mth.lerp((double) (i - from) / (to - from), values[from][axis], values[to][axis]);
				if (Math.abs(line - values[i][axis]) > tolerance) return false;
			}
		}
		return true;
	}

	private static double handle(JsonObject key, String field, int axis, double fallback) {
		if (!mode(key).equals("bezier")) return 0;
		return key.has(field) ? key.getAsJsonArray(field).get(axis).getAsDouble() : fallback;
	}

	private static double bezier(double a, double b, double c, double d, double s) {
		double r = 1 - s;
		return r * r * r * a + 3 * r * r * s * b + 3 * r * s * s * c + s * s * s * d;
	}

	private boolean turns(Animations.Kind kind, int axis) {
		if (!turned) return false;
		return kind == Animations.Kind.ROTATION && axis < 2 || kind == Animations.Kind.POSITION && axis == 0;
	}

	private JsonArray vector(JsonElement point, Animations.Kind kind) {
		JsonArray vector = new JsonArray();
		for (int axis = 0; axis < 3; axis++) {
			JsonElement json = point.getAsJsonObject().get(AXES[axis]);
			String text = json == null ? "" : json.getAsString().replace('\n', ' ').strip();
			if (text.isEmpty()) vector.add(kind == Animations.Kind.SCALE ? 1 : 0);
			else if (Animations.isNumber(text)) vector.add(number(Double.parseDouble(text) * (turns(kind, axis) ? -1 : 1)));
			else vector.add(turns(kind, axis) ? negate(text) : text);
		}
		return vector;
	}

	private static String negate(String formula) {
		String returned = formula.replaceAll("(?i)\\breturn\\b\\s*([^;]+)", "return -($1)");
		if (!returned.equals(formula)) return returned;
		if (formula.contains(";")) return formula;
		return "-(" + formula + ")";
	}

	private static JsonPrimitive number(double value) {
		double rounded = Math.round(value * 10000) / 10000.0;
		if (rounded == (long) rounded) return new JsonPrimitive((long) rounded);
		return new JsonPrimitive(rounded);
	}

	private static String time(double seconds) {
		return String.valueOf(Math.round(seconds * 10000) / 10000.0);
	}

	private void leaveOut(String what, Object... args) {
		leftOut.add(Component.translatable("ucm.import.left_out." + what, args));
	}
}
