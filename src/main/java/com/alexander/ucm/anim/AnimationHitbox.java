package com.alexander.ucm.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.move.Strike;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.Failures;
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
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

public final class AnimationHitbox {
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

	public record Source(ResourceLocation animation, HitboxRow row, String target, Expr actions) {
		public Where where() {
			return row.where();
		}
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
		List<JsonElement> list = HitboxRow.list(json);
		for (int i = 0; i < list.size(); i++) {
			Where where = json instanceof JsonArray ? at.index(i) : at;
			int before = errors.size();
			HitboxRow row = HitboxRow.parse(animation, list.get(i), i, where, parser, errors);
			if (!(list.get(i) instanceof JsonObject object)) continue;
			String target = "target";
			if (object.has("target")) {
				target = object.get("target") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
				if (!Parser.isName(target)) parser.fail(where.child("target"), "expected a variable name like \"victim\"");
				else if (target.equals("this") || target.equals("level")) parser.fail(where.child("target"), "$" + target + " is already something else here");
			}
			Expr actions = object.has("actions")
				? parser.expr(object.get("actions"), where.child("actions"))
				: parser.fail(where.child("actions"), "missing \"actions\"");
			if (errors.size() == before) sources.add(new Source(animation.id(), row, target, actions));
		}
	}

	void run(LivingEntity self, LivingEntity target, boolean first, @Nullable Vec3 way, Strike strike, Map<String, Object> values, int budget) {
		Frame frame = new Frame(frameSize);
		frame.obj(this.self, self);
		frame.obj(level, self.level());
		frame.obj(this.target, target);
		Ctx c = new Ctx(frame, budget);
		c.firstTarget(first);
		c.flight(way);
		c.strike(strike);
		AnimationValues.put(c, this.values, values);
		try {
			body.run(c);
		} catch (ScriptException e) {
			fail(e.getMessage(), e.where(), e.detail());
		}
	}

	void fail(String message) {
		fail(message, where(), message);
	}

	private void fail(String message, Where where, String detail) {
		if (failures++ > 0) return;
		firstFailure = message;
		Constants.LOGGER.error("UCM animation hitbox {} failed, further failures are only counted until the next reload: {}", where(), message);
		Failures.report(where, detail);
	}

	HitboxRow row() {
		return source.row;
	}

	public Where where() {
		return source.where();
	}

	public int failures() {
		return failures;
	}

	@Nullable
	public String firstFailure() {
		return firstFailure;
	}
}
