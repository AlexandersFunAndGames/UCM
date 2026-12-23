package com.alexander.ucm.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.move.Fields;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.MoveParser;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.Frame;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AnimationHitbox {
	private static final Set<String> KEYS = Set.of("from", "to", "shape", "range", "angle", "size", "offset", "yaw", "keyframes", "allies", "through_walls", "target", "actions");

	private final Source source;
	private final ActionNode body;
	private final int frameSize;
	private final int self;
	private final int level;
	private final int target;
	private final Map<String, Integer> values;
	private int failures;
	@Nullable
	private String firstFailure;

	public record Source(ResourceLocation animation, float from, float to, Move.Sweep sweep, boolean allies, boolean throughWalls, String target, Where where, Expr actions) {
	}

	public AnimationHitbox(Source source, ActionNode body, int frameSize, int self, int level, int target, Map<String, Integer> values) {
		this.source = source;
		this.body = body;
		this.frameSize = frameSize;
		this.self = self;
		this.level = level;
		this.target = target;
		this.values = values;
	}

	static void parse(Animation animation, JsonElement json, Where at, Parser parser, List<LoadError> errors, List<Source> sources) {
		if (!(json instanceof JsonArray list)) {
			row(animation, json, at, parser, errors, sources);
			return;
		}
		for (int i = 0; i < list.size(); i++) row(animation, list.get(i), at.index(i), parser, errors, sources);
	}

	private static void row(Animation animation, JsonElement json, Where where, Parser parser, List<LoadError> errors, List<Source> sources) {
		if (!(json instanceof JsonObject object)) {
			parser.fail(where, "expected a hitbox like {\"from\": 0.25, \"to\": 0.4, \"shape\": \"sphere\", \"range\": 3, \"actions\": []}");
			return;
		}
		int before = errors.size();
		String at = where.path() + ".";
		Fields.unknownKeys(object, KEYS, at, parser);
		float from = time(object, "from", animation, where, parser), to = time(object, "to", animation, where, parser);
		if (from >= to) parser.fail(where.child("to"), "has to be above \"from\"");

		Move.Shape shape = object.get("shape") instanceof JsonPrimitive p && p.isString() ? Fields.enumOf(Move.Shape.class, p.getAsString()) : null;
		if (shape == Move.Shape.BLADE || shape == Move.Shape.THROWN) shape = null;
		if (shape == null) parser.fail(where.child("shape"), object.has("shape") ? "expected \"sphere\", \"arc\" or \"box\"" : "missing \"shape\"");
		Move.Area area = MoveParser.area(object, shape, at, parser);
		float start = from < to ? from : 0, end = from < to ? to : animation.length();
		List<Move.Key> keys = MoveParser.keys(object, area, start, end, "seconds into the animation, " + start + " to " + end + (from < to ? " like the hitbox" : ""), at, parser);

		boolean allies = Fields.flag(object, "allies", false, at, parser), throughWalls = Fields.flag(object, "through_walls", false, at, parser);
		String target = "target";
		if (object.has("target")) {
			target = object.get("target") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
			if (!Parser.isName(target)) parser.fail(where.child("target"), "expected a variable name like \"victim\"");
			else if (target.equals("this") || target.equals("level")) parser.fail(where.child("target"), "$" + target + " is already something else here");
		}
		Expr actions = object.has("actions") ? parser.expr(object.get("actions"), where.child("actions")) : parser.fail(where.child("actions"), "missing \"actions\"");
		if (errors.size() == before) sources.add(new Source(animation.id(), from, to, new Move.Sweep(area, keys), allies, throughWalls, target, where, actions));
	}

	private static float time(JsonObject object, String key, Animation animation, Where where, Parser parser) {
		if (object.get(key) instanceof JsonPrimitive p && p.isNumber() && p.getAsFloat() >= 0 && p.getAsFloat() <= animation.length()) return p.getAsFloat();
		parser.fail(where.child(key), object.has(key) ? "expected seconds inside the animation, 0 to " + animation.length() : "missing \"" + key + "\"");
		return Float.NaN;
	}

	List<Move.Area> path(Pass pass) {
		double since = Math.max(pass.from(), source.from), until = Math.min(pass.to(), source.to);
		if (since >= until) return List.of();
		double length = source.to - source.from;
		return source.sweep.path((float) ((since - source.from) / length), (float) ((until - source.from) / length));
	}

	boolean canHit(LivingEntity self, LivingEntity entity) {
		return (source.allies || !Hits.allied(self, entity)) && (source.throughWalls || Hits.seen(self, entity));
	}

	void run(LivingEntity self, LivingEntity target, Map<String, Object> values, int budget) {
		Frame frame = new Frame(frameSize);
		frame.obj(this.self, self);
		frame.obj(level, self.level());
		frame.obj(this.target, target);
		Ctx c = new Ctx(frame, budget);
		AnimationValues.put(c, this.values, values);
		try {
			body.run(c);
		} catch (ScriptException e) {
			fail(e.getMessage());
		}
	}

	private void fail(String message) {
		if (failures++ > 0) return;
		firstFailure = message;
		Constants.LOGGER.error("UCM animation hitbox {} failed, further failures are only counted until the next reload: {}", source.where, message);
	}

	public Where where() {
		return source.where;
	}

	public int failures() {
		return failures;
	}

	@Nullable
	public String firstFailure() {
		return firstFailure;
	}
}
