package com.alexander.ucm.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Expr;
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
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class AnimationEvent {
	// a tiny loop at a huge speed would never get through its tick
	private static final int MAX_PASSES = 20;

	private final Source source;
	private final ActionNode body;
	private final int frameSize;
	private final int self;
	private final int level;
	private int failures;
	@Nullable
	private String firstFailure;

	public record Source(ResourceLocation animation, float time, Where where, Expr actions) {
	}

	public AnimationEvent(Source source, ActionNode body, int frameSize, int self, int level) {
		this.source = source;
		this.body = body;
		this.frameSize = frameSize;
		this.self = self;
		this.level = level;
	}

	public static List<Source> parse(Map<ResourceLocation, JsonElement> files, Map<Where, Animation> spots, List<LoadError> errors) {
		List<Source> sources = new ArrayList<>();
		new TreeMap<>(files).forEach((file, json) -> {
			if (!(json instanceof JsonObject root) || !(root.get("animations") instanceof JsonObject animations) || !root.has("ucm")) return;
			Parser parser = new Parser(file, errors);
			if (!(root.get("ucm") instanceof JsonObject entries)) {
				parser.fail("ucm", "expected an object like {\"animation.zombie.slam\": {\"events\": {}}}");
				return;
			}
			entries.entrySet().forEach(entry -> {
				Where where = new Where(file, "ucm").child(entry.getKey());
				Animation animation = spots.get(new Where(file, "animations").child(entry.getKey()));
				if (!animations.has(entry.getKey())) parser.fail(where, "there's no animation '" + entry.getKey() + "' in this file, renaming it in Blockbench leaves the old name here");
				else if (animation != null) entry(animation, entry.getValue(), where, parser, errors, sources);
			});
		});
		sources.sort(Comparator.comparing(Source::time));
		return sources;
	}

	private static void entry(Animation animation, JsonElement json, Where where, Parser parser, List<LoadError> errors, List<Source> sources) {
		if (!(json instanceof JsonObject object)) {
			parser.fail(where, "expected an object like {\"events\": {}}");
			return;
		}
		for (String key : object.keySet()) {
			if (!key.equals("events")) parser.fail(where.child(key), "unknown key '" + key + "'");
		}
		if (!object.has("events")) return;
		Where at = where.child("events");
		if (!(object.get("events") instanceof JsonObject events)) {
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

	static List<AnimationEvent> due(List<AnimationEvent> events, Animation animation, double from, double to) {
		List<AnimationEvent> due = new ArrayList<>();
		double length = animation.length();
		boolean loops = animation.loop() == Animation.Loop.LOOP && length > 0;
		long last = loops ? (long) (to / length) : 0;
		long first = loops ? Math.max((long) (Math.max(0, from) / length), last - MAX_PASSES) : 0;
		for (long pass = first; pass <= last; pass++) {
			for (AnimationEvent event : events) {
				double at = pass * length + event.source.time;
				if (at > from && at <= to) due.add(event);
			}
		}
		return due;
	}

	void run(Entity self, int budget) {
		Frame frame = new Frame(frameSize);
		frame.obj(this.self, self);
		frame.obj(level, self.level());
		try {
			body.run(new Ctx(frame, budget));
		} catch (ScriptException e) {
			fail(e.getMessage());
		}
	}

	private void fail(String message) {
		if (failures++ > 0) return;
		firstFailure = message;
		Constants.LOGGER.error("UCM animation event {} failed, further failures are only counted until the next reload: {}", source.where, message);
	}

	public int failures() {
		return failures;
	}

	@Nullable
	public String firstFailure() {
		return firstFailure;
	}
}
