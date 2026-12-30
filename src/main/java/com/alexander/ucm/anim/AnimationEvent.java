package com.alexander.ucm.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.Failures;
import com.alexander.ucm.script.Frame;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class AnimationEvent {
	private final Source source;
	private final ActionNode body;
	private final int frameSize;
	private final int self;
	private final int level;
	private final Map<String, Integer> values;
	private int failures;
	@Nullable
	private String firstFailure;

	public record Source(ResourceLocation animation, float time, Where where, Expr actions) {
	}

	public AnimationEvent(Source source, ActionNode body, int frameSize, int self, int level, Map<String, Integer> values) {
		this.source = source;
		this.body = body;
		this.frameSize = frameSize;
		this.self = self;
		this.level = level;
		this.values = values;
	}

	static void parse(Animation animation, JsonElement json, Where at, Parser parser, List<LoadError> errors, List<Source> sources) {
		if (!(json instanceof JsonObject events)) {
			parser.fail(at, "expected an object like {\"0.5\": []}, with seconds into the animation");
			return;
		}
		events.entrySet().forEach(event -> {
			String key = event.getKey();
			Where spot = at.child(key);
			if (!Animations.isNumber(key)) {
				parser.fail(spot, "'" + key + "' isn't a number of seconds");
				return;
			}
			float time = Float.parseFloat(key);
			if (time < 0 || time > animation.length()) {
				parser.fail(spot, "'" + key + "' isn't inside the animation, it goes from 0 to " + animation.length() + " seconds");
				return;
			}
			int before = errors.size();
			Expr actions = parser.expr(event.getValue(), spot);
			if (errors.size() == before) sources.add(new Source(animation.id(), time, spot, actions));
		});
	}

	static List<AnimationEvent> due(List<AnimationEvent> events, List<Pass> passes) {
		List<AnimationEvent> due = new ArrayList<>();
		for (Pass pass : passes) {
			for (AnimationEvent event : events) {
				if (event.source.time > pass.from() && event.source.time <= pass.to()) due.add(event);
			}
		}
		return due;
	}

	void run(Entity self, Map<String, Object> values, int budget) {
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
		Constants.LOGGER.error("UCM animation event {} failed, further failures are only counted until the next reload: {}", source.where, firstFailure);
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
