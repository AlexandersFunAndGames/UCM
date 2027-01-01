package com.alexander.ucm.move;

import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.anim.PlayRows;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static com.alexander.ucm.move.Fields.*;

public final class MoveParser {
	private static final Set<String> SPOT_KEYS = Set.of("to", "easing");
	private static final Set<String> AIM_KEYS = Set.of("range", "angle", "gap", "stretch");
	private static final Set<String> AREA_KEYS = Set.of("range", "angle", "size", "offset", "yaw", "height");
	public static final float MAX_RANGE = 64;
	public static final int MAX_FREEZE = 10;
	public static final float MAX_SHAKE = 5;
	public static final float MAX_IMPULSE = 4;
	public static final float MAX_DAMAGE = 100;
	public static final float MAX_STRETCH = 10;

	@Nullable
	public static Component name(JsonElement json, Parser parser) {
		return text(json, "name", parser);
	}

	@Nullable
	public static Component text(JsonElement json, String key, Parser parser) {
		if (json instanceof JsonPrimitive p && p.isString() && !p.getAsString().isBlank()) return Component.translatable(p.getAsString());
		Optional<Component> text = json instanceof JsonObject ? ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, json).result() : Optional.empty();
		return text.isPresent() ? text.get() : parser.fail(key, "expected a lang key, plain text or a text component");
	}

	public static Move.Movement movement(JsonObject object, float start, float end, String times, String at, Parser parser) {
		Vec3 impulse = object.has("impulse") ? vector(object.get("impulse"), at + "impulse", MAX_IMPULSE, false, parser) : Vec3.ZERO;
		boolean body = false;
		if (object.has("relative")) {
			String relative = object.get("relative") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
			if (relative.equals("body")) body = true;
			else if (!relative.equals("look")) parser.fail(at + "relative", "expected \"look\" or \"body\"");
		}
		float input = number(object, "input", 1, MAX_IMPULSE, at, parser);
		boolean turn = flag(object, "turn", true, at, parser);
		List<Move.Spot> keys = new ArrayList<>();
		if (object.get("keyframes") instanceof JsonObject list && list.size() > 0) {
			if (object.has("impulse")) parser.fail(at + "keyframes", "use impulse or keyframes, not both");
			list.entrySet().forEach(entry -> spot(entry.getKey(), entry.getValue(), start, end, times, keys, at + "keyframes." + entry.getKey(), parser));
			keys.sort(Comparator.comparingDouble(Move.Spot::at));
		} else if (object.has("keyframes")) {
			parser.fail(at + "keyframes", "expected keyframes by time, like {\"" + end + "\": [2, 3, 0]}");
		}
		Move.Aim aim = object.has("aim") ? aim(object.get("aim"), at + "aim", parser) : null;
		return new Move.Movement(impulse, List.copyOf(keys), flag(object, "reset", false, at, parser), body, input, turn, aim);
	}

	@Nullable
	private static Move.Aim aim(JsonElement json, String path, Parser parser) {
		if (!(json instanceof JsonObject object)) {
			parser.fail(path, "expected an aim like {\"range\": 5, \"angle\": 60, \"gap\": 0.5, \"stretch\": 1.5}");
			return null;
		}
		String at = path + ".";
		unknownKeys(object, AIM_KEYS, at, parser);
		return new Move.Aim(number(object, "range", 5, MAX_RANGE, at, parser), number(object, "angle", 60, 360, at, parser),
			number(object, "gap", 0.5F, MAX_RANGE, at, parser), number(object, "stretch", 1.5F, MAX_STRETCH, at, parser));
	}

	private static void spot(String name, JsonElement json, float start, float end, String times, List<Move.Spot> keys, String path, Parser parser) {
		float time = Animations.isNumber(name) ? (Float.parseFloat(name) - start) / (end - start) : 0;
		if (time <= 0 || time > 1) {
			parser.fail(path, name.startsWith("$") ? PlayRows.FIXED_TIME : "expected " + times);
			return;
		}
		if (keys.stream().anyMatch(key -> key.at() == time)) {
			parser.fail(path, "there's already a keyframe at that time");
			return;
		}
		Easing easing = Easing.LINEAR;
		if (json instanceof JsonObject key) {
			unknownKeys(key, SPOT_KEYS, path + ".", parser);
			if (key.has("easing")) easing = key.get("easing") instanceof JsonPrimitive p && p.isString() ? Easing.byName(p.getAsString()) : null;
			if (easing == null || easing == Easing.STEP || easing == Easing.CATMULLROM) {
				parser.fail(path + ".easing", "expected an easing like \"easeOutQuad\"");
			}
			json = key.get("to");
			path += ".to";
		}
		keys.add(new Move.Spot(time, vector(json, path, MAX_RANGE, false, parser), easing));
	}

	public static InteractionHand hand(JsonObject object, String at, Parser parser) {
		if (!object.has("hand")) return InteractionHand.MAIN_HAND;
		String name = object.get("hand") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
		if (name.equals("off")) return InteractionHand.OFF_HAND;
		if (!name.equals("main")) parser.fail(at + "hand", "expected \"main\" or \"off\"");
		return InteractionHand.MAIN_HAND;
	}

	public static void bladeKeys(JsonObject object, String at, Parser parser) {
		for (String key : List.of("offset", "yaw", "keyframes")) {
			if (object.has(key)) parser.fail(at + key, "blade hits follow the animation, they don't use " + key);
		}
	}

	public static void thrownKeys(JsonObject object, String end, Move.Area area, String at, Parser parser) {
		for (String key : List.of("offset", "yaw", "keyframes", end)) {
			if (object.has(key)) parser.fail(at + key, "thrown hits fly where you look, they don't use " + key);
		}
		if (object.has("hand")) parser.fail(at + "hand", "thrown hits are always the main hand");
		if (area.range() > 0 && area.range() < 1) parser.fail(at + "range", "expected blocks, 1 to " + (int) MAX_RANGE);
	}

	@Nullable
	public static Move.Thrown thrown(JsonObject object, @Nullable Move.Shape shape, String at, Parser parser) {
		if (shape != Move.Shape.THROWN) {
			for (String key : List.of("speed", "width", "pierce", "returns", "recall", "spin", "tilt")) {
				if (object.has(key)) parser.fail(at + key, "only thrown hits use " + key);
			}
			return null;
		}
		int pierce = 0;
		if (object.get("pierce") instanceof JsonPrimitive p && Parser.whole(p) && p.getAsInt() >= 0) pierce = p.getAsInt();
		else if (object.has("pierce")) parser.fail(at + "pierce", "expected a whole number, 0 goes through everyone");
		float speed = number(object, "speed", 1.2F, 0.1F, 4, at, parser);
		float width = number(object, "width", 0.8F, 0.1F, 4, at, parser);
		return new Move.Thrown(speed, width, pierce, flag(object, "returns", true, at, parser), flag(object, "recall", false, at, parser),
			number(object, "spin", 40, -180, 180, at, parser), number(object, "tilt", 0, -180, 180, at, parser));
	}

	public static Move.Area area(JsonObject object, @Nullable Move.Shape shape, String at, Parser parser) {
		return area(object, new Move.Area(shape, 0, 90, Vec3.ZERO, Vec3.ZERO, 0, 0), shape != Move.Shape.BLADE, at, parser);
	}

	// file times run start to end, parsed keys 0 to 1
	public static List<Move.Key> keys(JsonObject object, Move.Area area, float start, float end, String times, String at, Parser parser) {
		List<Move.Key> keys = new ArrayList<>();
		if (object.get("keyframes") instanceof JsonObject list && list.size() > 0) {
			list.entrySet().forEach(entry -> {
				String path = at + "keyframes." + entry.getKey();
				float time = Animations.isNumber(entry.getKey()) ? (Float.parseFloat(entry.getKey()) - start) / (end - start) : -1;
				if (time < 0 || time > 1) {
					parser.fail(path, entry.getKey().startsWith("$") ? PlayRows.FIXED_TIME : "expected " + times);
				} else if (keys.stream().anyMatch(key -> key.at() == time)) {
					parser.fail(path, "there's already a keyframe at that time");
				} else if (entry.getValue() instanceof JsonObject key) {
					unknownKeys(key, AREA_KEYS, path + ".", parser);
					keys.add(new Move.Key(time, area(key, area, false, path + ".", parser)));
				} else {
					parser.fail(path, "expected an object");
				}
			});
			keys.sort(Comparator.comparingDouble(Move.Key::at));
		} else if (object.has("keyframes")) {
			parser.fail(at + "keyframes", "expected keyframes by time, like {\"" + start + "\": {\"yaw\": -60}, \"" + end + "\": {\"yaw\": 60}}");
		}
		return List.copyOf(keys);
	}

	private static Move.Area area(JsonObject object, Move.Area base, boolean required, String at, Parser parser) {
		Move.Shape shape = base.shape();
		float range = base.range();
		Vec3 size = base.size();
		if (shape == Move.Shape.BOX) {
			if (object.has("range")) parser.fail(at + "range", "box hits use size, not range");
			if (object.has("size")) size = vector(object.get("size"), at + "size", MAX_RANGE, true, parser);
			else if (required) parser.fail(at + "size", "missing \"size\", like [2, 2, 3]");
		} else if (shape != null) {
			if (object.has("size")) parser.fail(at + "size", "only box hits use size");
			if (object.get("range") instanceof JsonPrimitive p && p.isNumber() && inRange(p.getAsFloat(), 0, MAX_RANGE, false)) range = p.getAsFloat();
			else if (required || object.has("range")) {
				parser.fail(at + "range", object.has("range") ? "expected blocks above 0, up to " + (int) MAX_RANGE : "missing \"range\"");
			}
		}
		float angle = base.angle();
		if (shape == Move.Shape.ARC && object.has("angle")) {
			if (object.get("angle") instanceof JsonPrimitive p && p.isNumber() && inRange(p.getAsFloat(), 0, 360, false)) angle = p.getAsFloat();
			else parser.fail(at + "angle", "expected degrees, above 0 and up to 360");
		} else if (shape != null && shape != Move.Shape.ARC && object.has("angle")) {
			parser.fail(at + "angle", "only arc hits use angle");
		}
		float height = base.height();
		if (shape == Move.Shape.ARC) height = number(object, "height", height, MAX_RANGE, at, parser);
		else if (shape != null && object.has("height")) parser.fail(at + "height", "only arc hits use height");
		Vec3 offset = object.has("offset") ? vector(object.get("offset"), at + "offset", MAX_RANGE, false, parser) : base.offset();
		float yaw = base.yaw();
		if (object.get("yaw") instanceof JsonPrimitive p && p.isNumber() && Math.abs(p.getAsFloat()) <= 360) yaw = p.getAsFloat();
		else if (object.has("yaw")) parser.fail(at + "yaw", "expected degrees, -360 to 360");
		return new Move.Area(shape, range, angle, size, offset, yaw, height);
	}

	private static Vec3 vector(JsonElement json, String path, float max, boolean positive, Parser parser) {
		if (json instanceof JsonArray array && array.size() == 3) {
			double[] values = new double[3];
			for (int i = 0; i < 3; i++) {
				if (array.get(i) instanceof JsonPrimitive p && p.isNumber() && inRange(p.getAsDouble(), positive ? 0 : -max, max, !positive)) {
					values[i] = p.getAsDouble();
				} else {
					parser.fail(path + "[" + i + "]",
						(positive ? "expected a number above 0" : "expected a number from -" + (int) max) + ", up to " + (int) max);
				}
			}
			return new Vec3(values[0], values[1], values[2]);
		}
		parser.fail(path, positive ? "expected [width, height, depth]" : "expected [forward, up, right]");
		return Vec3.ZERO;
	}

	private MoveParser() {
	}
}
