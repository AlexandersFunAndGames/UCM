package com.alexander.ucm.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.move.Fields;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AnimationTicks {
	private static final Set<String> KEYS = Set.of("from", "to", "actions");

	private final Source source;
	private final ActionNode body;
	private final int frameSize;
	private final int self;
	private final int level;
	private final Map<String, Integer> values;
	private int failures;
	@Nullable
	private String firstFailure;

	public record Source(ResourceLocation animation, float from, float to, Where where, Expr actions) {
	}

	public AnimationTicks(Source source, ActionNode body, int frameSize, int self, int level, Map<String, Integer> values) {
		this.source = source;
		this.body = body;
		this.frameSize = frameSize;
		this.self = self;
		this.level = level;
		this.values = values;
	}

	static void parse(Animation animation, JsonElement json, Where at, Parser parser, List<LoadError> errors, List<Source> sources) {
		List<JsonElement> list = HitboxRow.list(json);
		for (int i = 0; i < list.size(); i++) {
			Where where = json instanceof JsonArray ? at.index(i) : at;
			if (!(list.get(i) instanceof JsonObject object)) {
				parser.fail(where, "expected a row like {\"from\": 0.1, \"to\": 0.4, \"actions\": []}");
				continue;
			}
			int before = errors.size();
			Fields.unknownKeys(object, KEYS, where.path() + ".", parser);
			float from = AnimationRows.time(object, "from", animation, where, parser), to = AnimationRows.time(object, "to", animation, where, parser);
			if (from >= to) parser.fail(where.child("to"), "has to be above \"from\"");
			Expr actions = object.has("actions")
				? parser.expr(object.get("actions"), where.child("actions"))
				: parser.fail(where.child("actions"), "missing \"actions\"");
			if (errors.size() == before) sources.add(new Source(animation.id(), from, to, where, actions));
		}
	}

	boolean due(List<Pass> passes) {
		for (Pass pass : passes) {
			// a row that starts and ends between ticks still runs once
			if (pass.from() < pass.to() && pass.to() >= source.from && (pass.to() < source.to || pass.from() < source.from)) return true;
		}
		return false;
	}

	void run(LivingEntity self, Map<String, Object> values, int budget) {
		Frame frame = new Frame(frameSize);
		frame.obj(this.self, self);
		frame.obj(level, self.level());
		Ctx c = new Ctx(frame, budget);
		AnimationValues.put(c, this.values, values);
		try {
			body.run(c);
		} catch (ScriptException e) {
			fail(e);
		}
	}

	private void fail(ScriptException e) {
		if (failures++ > 0) return;
		firstFailure = e.getMessage();
		Constants.LOGGER.error("UCM animation ticks {} failed, further failures are only counted until the next reload: {}", source.where, firstFailure);
		Failures.report(e.where(), e.detail());
	}

	public int failures() {
		return failures;
	}

	@Nullable
	public String firstFailure() {
		return firstFailure;
	}
}
