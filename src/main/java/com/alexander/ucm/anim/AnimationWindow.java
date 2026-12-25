package com.alexander.ucm.anim;

import com.alexander.ucm.move.Fields;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

// linger is in ticks
public record AnimationWindow(String name, float from, float to, int linger, boolean early) {
	static final Set<String> KEYS = Set.of("from", "to", "linger", "early");

	public static Map<ResourceLocation, List<AnimationWindow>> load(Map<ResourceLocation, JsonElement> files, Map<Where, Animation> spots) {
		return AnimationRows.load(files, spots, "windows", AnimationWindow::parse);
	}

	static List<AnimationWindow> parse(Animation animation, JsonElement json, Where at, Parser parser, List<LoadError> errors) {
		if (!(json instanceof JsonObject object)) {
			parser.fail(at, "expected an object like {\"combo\": {\"from\": 0.4}}");
			return List.of();
		}
		List<AnimationWindow> windows = new ArrayList<>();
		object.entrySet().forEach(entry -> window(animation, entry.getKey(), entry.getValue(), at.child(entry.getKey()), parser, errors, windows));
		return List.copyOf(windows);
	}

	private static void window(Animation animation, String name, JsonElement json, Where where, Parser parser, List<LoadError> errors, List<AnimationWindow> windows) {
		int before = errors.size();
		if (!Parser.isName(name)) parser.fail(where, "'" + name + "' can't be a name, use one like \"combo\"");
		if (!(json instanceof JsonObject object)) {
			parser.fail(where, "expected a window like {\"from\": 0.4, \"to\": 0.6}");
			return;
		}
		String at = where.path() + ".";
		Fields.unknownKeys(object, KEYS, at, parser);
		object.entrySet().stream().filter(field -> PlayRows.worksOut(field.getValue()))
			.forEach(field -> parser.fail(where.child(field.getKey()),
				"windows take no values or blocks, a client needs them before the server worked anything out"));
		if (errors.size() != before) return;
		float from = AnimationRows.time(object, "from", animation, where, parser),
			to = object.has("to") ? AnimationRows.time(object, "to", animation, where, parser) : animation.length();
		if (from >= to) {
			if (object.has("to")) parser.fail(where.child("to"), "has to be above \"from\"");
			else parser.fail(where.child("from"), "has to be before the animation's end");
		}
		int linger = 0;
		if (object.has("linger") && to < animation.length())
			parser.fail(where.child("linger"), "only a window that lasts to the animation's end can linger");
		else linger = Fields.whole(object, "linger", name.equals("combo") && to == animation.length() ? 10 : 0, Moves.MAX_TICKS, at, parser);
		boolean early = Fields.flag(object, "early", false, at, parser);
		if (errors.size() == before) windows.add(new AnimationWindow(name, from, to, linger, early));
	}
}
