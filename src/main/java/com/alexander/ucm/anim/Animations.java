package com.alexander.ucm.anim;

import com.alexander.ucm.anim.Animation.Original;
import com.alexander.ucm.anim.molang.Molang;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.CompileException;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class Animations {
	static final String[] UNSUPPORTED = {"start_delay", "loop_delay", "anim_time_update", "blend_weight"};
	private static final Set<String> KEYFRAME_FIELDS = Set.of("pre", "post", "vector", "lerp_mode", "easing", "easingArgs");

	public enum Kind {
		ROTATION(Mth.DEG_TO_RAD, Mth.DEG_TO_RAD, Mth.DEG_TO_RAD), POSITION(1, -1, 1), SCALE(1, 1, 1);

		private final float[] factor;

		Kind(float... factor) {
			this.factor = factor;
		}

		public float factor(int axis) {
			return factor[axis];
		}

		public String key() {
			return name().toLowerCase(Locale.ROOT);
		}

		@Nullable
		public Animation.Channel of(Animation.Bone bone) {
			return switch (this) {
				case ROTATION -> bone.rotation();
				case POSITION -> bone.position();
				case SCALE -> bone.scale();
			};
		}
	}

	private record Slots(float[] values, @Nullable Molang[] expressions) {
	}

	public static Map<ResourceLocation, Animation> load(Map<ResourceLocation, JsonElement> files, List<LoadError> errors) {
		return load(files, errors, new HashMap<>());
	}

	public static Map<ResourceLocation, Animation> load(Map<ResourceLocation, JsonElement> files, List<LoadError> errors, Map<Animation, JsonObject> replacing) {
		return load(files, errors, replacing, new HashMap<>());
	}

	public static Map<ResourceLocation, Animation> load(Map<ResourceLocation, JsonElement> files, List<LoadError> errors, Map<Animation, JsonObject> replacing,
		Map<Where, Animation> spots) {
		return load(files, errors, replacing, spots, null);
	}

	// null takes any query
	public static Map<ResourceLocation, Animation> load(Map<ResourceLocation, JsonElement> files, List<LoadError> errors, Map<Animation, JsonObject> replacing,
		Map<Where, Animation> spots, @Nullable Set<ResourceLocation> queries) {
		Map<ResourceLocation, Animation> animations = new HashMap<>();
		Map<ResourceLocation, ResourceLocation> fileOf = new HashMap<>();
		Map<Original, Map<ResourceLocation, ResourceLocation>> copies = new HashMap<>();
		new TreeMap<>(files).forEach((file, json) -> parse(file, json, errors, queries).forEach((name, animation) -> {
			ResourceLocation other = fileOf.putIfAbsent(animation.id(), file);
			if (other != null) {
				errors.add(new LoadError(file, "animations", "animation " + animation.id() + " is already defined in " + other));
				return;
			}
			if (animation.replaces()) {
				ResourceLocation copy = copies.computeIfAbsent(animation.copyOf(), o -> new HashMap<>()).putIfAbsent(animation.state(), animation.id());
				if (copy != null) {
					errors.add(new LoadError(new Where(file, "animations").child(name).child("replaces_original"),
						copy + " already replaces " + animation.copyOf().animation() + " in " + animation.copyOf().file()));
					return;
				}
				replacing.put(animation, json.getAsJsonObject().getAsJsonObject("animations").getAsJsonObject(name));
			}
			animations.put(animation.id(), animation);
			spots.put(new Where(file, "animations").child(name), animation);
		}));
		return animations;
	}

	@Nullable
	public static Animation parse(ResourceLocation file, String name, JsonElement json) {
		return parse(file, name, json, new ArrayList<>(), null);
	}

	@Nullable
	public static Animation parse(ResourceLocation file, String name, JsonElement json, List<LoadError> errors, @Nullable Set<ResourceLocation> queries) {
		JsonObject list = new JsonObject();
		list.add(name, json);
		JsonObject root = new JsonObject();
		root.add("animations", list);
		return load(Map.of(file, root), errors, new HashMap<>(), new HashMap<>(), queries).values().stream().findFirst().orElse(null);
	}

	private static Map<String, Animation> parse(ResourceLocation file, JsonElement json, List<LoadError> errors, @Nullable Set<ResourceLocation> queries) {
		Where where = new Where(file, "animations");
		if (!(json instanceof JsonObject root) || !(root.get("animations") instanceof JsonObject list) || list.isEmpty()) {
			errors.add(new LoadError(where, "expected an object of animations, like a Blockbench \"Bedrock animation\" export"));
			return Map.of();
		}
		Map<String, Animation> animations = new LinkedHashMap<>();
		for (Map.Entry<String, JsonElement> entry : list.entrySet()) {
			try {
				Animation animation = animation(file, entry.getKey(), entry.getValue(), where.child(entry.getKey()), queries);
				if (root.get("ucm") instanceof JsonObject rows && rows.get(entry.getKey()) instanceof JsonObject about)
					animation = animation.posed(poses(about, new Where(file, "ucm").child(entry.getKey()), errors));
				animations.put(entry.getKey(), animation);
			} catch (CompileException e) {
				errors.add(new LoadError(e.where(), e.getMessage()));
			}
		}
		return animations;
	}

	// from the "ucm" section, true where a bone replaces the normal pose
	public static Map<String, Boolean> poses(JsonObject rows, Where where, List<LoadError> errors) {
		JsonElement json = rows.get("poses");
		if (json == null) return Map.of();
		Where at = where.child("poses");
		if (!(json instanceof JsonObject bones)) {
			errors.add(new LoadError(at, "expected an object like {\"head\": \"add\"}"));
			return Map.of();
		}
		Map<String, Boolean> poses = new HashMap<>();
		bones.entrySet().forEach(bone -> {
			String mode = bone.getValue() instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
			if (mode.equals("replace") || mode.equals("add")) poses.put(bone.getKey(), mode.equals("replace"));
			else errors.add(new LoadError(at.child(bone.getKey()), "expected \"replace\" or \"add\""));
		});
		return Map.copyOf(poses);
	}

	public static String path(String name) {
		return name.startsWith("animation.") ? name.substring("animation.".length()) : name;
	}

	private static Animation animation(ResourceLocation file, String name, JsonElement json, Where where, @Nullable Set<ResourceLocation> queries) {
		String path = path(name);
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
			if (p.isBoolean()) loop = Animation.Loop.of(p.getAsBoolean());
			else if (p.isString() && p.getAsString().equals("hold_on_last_frame")) loop = Animation.Loop.HOLD;
			else throw new CompileException(where.child("loop"), "expected true, false or \"hold_on_last_frame\"");
		}
		boolean override = bool(object, "override_previous_animation", where);
		Original copyOf = object.has("copy_of") ? original(object.get("copy_of"), where.child("copy_of")) : null;
		boolean replaces = bool(object, "replaces_original", where);
		if (replaces && copyOf == null) throw new CompileException(where.child("replaces_original"), "only works with copy_of");
		boolean onlyStanding = bool(object, "only_standing", where);
		ResourceLocation state = null;
		if (object.has("state")) {
			if (!replaces) throw new CompileException(where.child("state"), "only works with replaces_original");
			state = object.get("state") instanceof JsonPrimitive p ? Parser.id(p.getAsString(), file.getNamespace()) : null;
			if (state == null) throw new CompileException(where.child("state"), "expected a state id, like \"mypack:rage\"");
		}

		Map<String, Animation.Bone> bones = new HashMap<>();
		float lastKey = 0;
		JsonElement bonesJson = object.has("bones") ? object.get("bones") : new JsonObject();
		if (!(bonesJson instanceof JsonObject boneList)) throw new CompileException(where.child("bones"), "expected an object of bones");
		for (Map.Entry<String, JsonElement> bone : boneList.entrySet()) {
			Where at = where.child("bones").child(bone.getKey());
			if (!(bone.getValue() instanceof JsonObject channels)) throw new CompileException(at, "expected an object with rotation, position or scale");
			Animation.Channel rotation = channel(channels.get("rotation"), at.child("rotation"), Kind.ROTATION, copyOf != null);
			Animation.Channel position = channel(channels.get("position"), at.child("position"), Kind.POSITION, copyOf != null);
			Animation.Channel scale = channel(channels.get("scale"), at.child("scale"), Kind.SCALE, copyOf != null);
			for (Animation.Channel channel : new Animation.Channel[] {rotation, position, scale}) {
				if (channel == null) continue;
				lastKey = Math.max(lastKey, channel.lastTime());
				if (queries != null) channel.formulas().forEach(formula -> formula.check(queries, replaces));
			}
			bones.put(bone.getKey(), new Animation.Bone(rotation, position, scale));
		}
		float length = object.has("animation_length") ? number(object.get("animation_length"), where.child("animation_length")) : lastKey;
		if (length < 0) throw new CompileException(where.child("animation_length"), "can't be negative");
		return new Animation(id, length, loop, override, Map.copyOf(bones), copyOf, replaces, onlyStanding, state, Map.of());
	}

	private static boolean bool(JsonObject object, String field, Where where) {
		if (!object.has(field)) return false;
		if (!(object.get(field) instanceof JsonPrimitive p) || !p.isBoolean()) throw new CompileException(where.child(field), "expected true or false");
		return p.getAsBoolean();
	}

	private static Original original(JsonElement json, Where where) {
		if (json instanceof JsonObject object && object.get("file") instanceof JsonPrimitive path && object.get("animation") instanceof JsonPrimitive name) {
			ResourceLocation file = ResourceLocation.tryParse(path.getAsString());
			if (file != null) return new Original(file, name.getAsString());
		}
		throw new CompileException(where, "expected a file and an animation, like {\"file\": \"somemod:animations/mob.animation.json\", \"animation\": \"attack\"}");
	}

	@Nullable
	private static Animation.Channel channel(JsonElement json, Where where, Kind kind, boolean copy) {
		if (json == null) return null;
		if (json instanceof JsonObject object && object.size() == 1 && object.has("vector") && !(object.get("vector") instanceof JsonObject))
			return channel(object.get("vector"), where.child("vector"), kind, copy);
		if (!(json instanceof JsonObject keys)) {
			Slots slots = vector(json, where, kind);
			return new Animation.Channel(new float[] {0}, slots.values, slots.values, new byte[] {Animation.Channel.LINEAR}, slots.expressions, slots.expressions,
				slots.expressions == null ? null : kind.factor, null, null, null);
		}
		if (keys.isEmpty()) throw new CompileException(where, "expected at least one keyframe");
		TreeMap<Float, String> sorted = new TreeMap<>();
		for (String key : keys.keySet()) {
			if (sorted.put(time(key, where.child(key)), key) != null) throw new CompileException(where.child(key), "two keyframes at the same time");
		}
		int n = sorted.size(), i = 0;
		float[] times = new float[n], pre = new float[n * 3], post = new float[n * 3];
		byte[] modes = new byte[n];
		Molang[] preExpr = new Molang[n * 3], postExpr = new Molang[n * 3];
		Easing[] easings = new Easing[n];
		float[] easingArgs = new float[n];
		boolean[] split = new boolean[n];
		Arrays.fill(easings, Easing.LINEAR);
		Arrays.fill(easingArgs, Float.NaN);
		boolean molang = false, eased = false;
		for (Map.Entry<Float, String> entry : sorted.entrySet()) {
			Where at = where.child(entry.getValue());
			JsonElement value = keys.get(entry.getValue());
			times[i] = entry.getKey();
			Slots before, after;
			if (value instanceof JsonObject key) {
				for (String field : key.keySet()) {
					if (!KEYFRAME_FIELDS.contains(field))
						throw new CompileException(at.child(field), "unknown keyframe field, use pre, post, vector, lerp_mode, easing or easingArgs");
				}
				if (key.has("vector")) {
					if (key.has("pre") || key.has("post")) throw new CompileException(at.child("vector"), "use vector or pre and post, not both");
					before = after = vector(key.get("vector"), at.child("vector"), kind);
				} else {
					if (!key.has("pre") && !key.has("post")) throw new CompileException(at, "a keyframe object needs pre, post or vector");
					before = key.has("pre") ? vector(key.get("pre"), at.child("pre"), kind) : null;
					after = key.has("post") ? vector(key.get("post"), at.child("post"), kind) : before;
					if (before == null) before = after;
					split[i] = copy && key.has("pre") && key.has("post");
				}
				modes[i] = key.has("lerp_mode") ? lerpMode(key.get("lerp_mode"), at.child("lerp_mode")) : Animation.Channel.LINEAR;
				if (key.has("easing")) {
					easings[i] = easing(key.get("easing"), at.child("easing"));
					eased = true;
				}
				if (key.has("easingArgs")) easingArgs[i] = easingArg(key.get("easingArgs"), at.child("easingArgs"));
				if (easings[i] == Easing.STEP && easingArgs[i] < 2) throw new CompileException(at.child("easingArgs"), "step needs 2 or more steps");
			} else {
				before = after = vector(value, at, kind);
			}
			System.arraycopy(before.values, 0, pre, i * 3, 3);
			System.arraycopy(after.values, 0, post, i * 3, 3);
			if (before.expressions != null) System.arraycopy(before.expressions, 0, preExpr, i * 3, 3);
			if (after.expressions != null) System.arraycopy(after.expressions, 0, postExpr, i * 3, 3);
			molang |= before.expressions != null || after.expressions != null;
			i++;
		}
		return new Animation.Channel(times, pre, post, modes, molang ? preExpr : null, molang ? postExpr : null, molang ? kind.factor : null,
			eased ? easings : null, eased ? easingArgs : null, eased ? split : null);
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

	private static Easing easing(JsonElement json, Where where) {
		Easing easing = json instanceof JsonPrimitive p && p.isString() ? Easing.byName(p.getAsString()) : null;
		if (easing == null) throw new CompileException(where, "unknown easing " + json + ", use a GeckoLib easing like easeInQuad, easeOutBack or catmullrom");
		return easing;
	}

	// GeckoLib only reads the first arg too
	private static float easingArg(JsonElement json, Where where) {
		if (!(json instanceof JsonArray array)) throw new CompileException(where, "expected a list of numbers, like [2]");
		for (int i = 0; i < array.size(); i++) number(array.get(i), where.index(i));
		return array.isEmpty() ? Float.NaN : number(array.get(0), where.index(0));
	}

	private static Slots vector(JsonElement json, Where where, Kind kind) {
		// the geckolib plugin wraps smooth pre and post in a vector object
		if (json instanceof JsonObject object && object.has("vector")) return vector(object.get("vector"), where.child("vector"), kind);
		float[] values = new float[3];
		Molang[] expressions = new Molang[3];
		boolean molang = false;
		if (json instanceof JsonArray array) {
			if (array.size() != 3) throw new CompileException(where, "expected [x, y, z]");
			for (int i = 0; i < 3; i++) {
				Molang expression = expression(array.get(i), where.index(i));
				if (expression != null) {
					expressions[i] = expression;
					molang = true;
				} else {
					values[i] = number(array.get(i), where.index(i)) * kind.factor[i];
				}
			}
		} else if (kind == Kind.SCALE) {
			Molang expression = expression(json, where);
			if (expression != null) {
				Arrays.fill(expressions, expression);
				molang = true;
			} else {
				Arrays.fill(values, number(json, where));
			}
		} else {
			throw new CompileException(where, "expected [x, y, z], a single number only works for scale");
		}
		return new Slots(values, molang ? expressions : null);
	}

	@Nullable
	private static Molang expression(JsonElement json, Where where) {
		if (!(json instanceof JsonPrimitive p) || !p.isString() || isNumber(p.getAsString())) return null;
		return Molang.compile(p.getAsString(), where);
	}

	public static boolean isNumber(String text) {
		try {
			return Float.isFinite(Float.parseFloat(text.trim()));
		} catch (NumberFormatException e) {
			return false;
		}
	}

	private static float number(JsonElement json, Where where) {
		if (!(json instanceof JsonPrimitive p) || p.isBoolean()) throw new CompileException(where, "expected a number");
		if (p.isNumber()) return p.getAsFloat();
		if (isNumber(p.getAsString())) return Float.parseFloat(p.getAsString().trim());
		throw new CompileException(where, "expected a number, got \"" + p.getAsString() + "\"");
	}

	private Animations() {
	}
}
