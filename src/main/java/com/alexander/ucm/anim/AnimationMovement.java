package com.alexander.ucm.anim;

import com.alexander.ucm.move.Fields;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.MoveParser;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record AnimationMovement(Where where, float from, float to, Move.Movement movement) {
	static final Set<String> KEYS = Set.of("from", "to", "impulse", "keyframes", "reset", "relative", "input", "turn");

	record Start(Where row, float heading, boolean floats) {
	}

	public static Map<ResourceLocation, List<AnimationMovement>> load(Map<ResourceLocation, JsonElement> files, Map<Where, Animation> spots) {
		Map<ResourceLocation, List<AnimationMovement>> movements = new HashMap<>();
		List<LoadError> errors = new ArrayList<>();
		files.forEach((file, json) -> {
			if (!(json instanceof JsonObject root) || !(root.get("ucm") instanceof JsonObject entries)) return;
			Parser parser = new Parser(file, errors);
			entries.entrySet().forEach(entry -> {
				Animation animation = spots.get(new Where(file, "animations").child(entry.getKey()));
				if (animation == null || !(entry.getValue() instanceof JsonObject object) || !object.has("movement")) return;
				Where where = new Where(file, "ucm").child(entry.getKey()).child("movement");
				movements.put(animation.id(), parse(animation, object.get("movement"), where, parser, errors));
			});
		});
		return movements;
	}

	static List<AnimationMovement> parse(Animation animation, JsonElement json, Where at, Parser parser, List<LoadError> errors) {
		List<AnimationMovement> rows = new ArrayList<>();
		if (json instanceof JsonArray list) {
			for (int i = 0; i < list.size(); i++) row(animation, list.get(i), at.index(i), parser, errors, rows);
		} else {
			row(animation, json, at, parser, errors, rows);
		}
		rows.sort(Comparator.comparing(AnimationMovement::from));
		return List.copyOf(rows);
	}

	private static void row(Animation animation, JsonElement json, Where where, Parser parser, List<LoadError> errors, List<AnimationMovement> rows) {
		if (!(json instanceof JsonObject object)) {
			parser.fail(where, "expected a movement like {\"from\": 0.2, \"to\": 0.5, \"keyframes\": {\"0.5\": [2, 0, 0]}}");
			return;
		}
		int before = errors.size();
		String at = where.path() + ".";
		Fields.unknownKeys(object, KEYS, at, parser);
		float from = AnimationRows.time(object, "from", animation, where, parser), to = AnimationRows.time(object, "to", animation, where, parser);
		if (from >= to) parser.fail(where.child("to"), "has to be above \"from\"");
		float start = from < to ? from : 0, end = from < to ? to : animation.length();
		Move.Movement movement = MoveParser.movement(object, start, end, "seconds into the animation, above " + start + " up to " + end + (from < to ? " like the movement" : ""), at, parser);
		for (AnimationMovement other : rows) {
			if (!(from < to) || from >= other.to || other.from >= to) continue;
			parser.fail(where, "overlaps " + other.where.path() + ", only one can move at a time");
			break;
		}
		if (errors.size() == before) rows.add(new AnimationMovement(where, from, to, movement));
	}

	@Nullable
	Start move(LivingEntity entity, Pass pass, @Nullable Start start) {
		if (pass.to() < from || pass.from() >= to) return start;
		boolean starts = pass.from() < from;
		if (starts || start == null || !start.row.equals(where)) start = new Start(where, movement.body() ? entity.yBodyRot : entity.getYHeadRot(), movement.floats(entity.onGround()));
		if (starts) {
			if (movement.reset()) entity.setDeltaMovement(Vec3.ZERO);
			if (!movement.impulse().equals(Vec3.ZERO)) entity.push(movement.push(start.heading, entity.getXRot()));
		}
		float since = progress(pass.from());
		if (!movement.moves(since) || entity.isPassenger()) return start;
		Vec3 way = Move.Movement.turned(movement.at(progress(pass.to())).subtract(movement.at(since)), start.heading);
		double falling = entity.getDeltaMovement().y;
		if (!start.floats && entity.onGround()) way = way.add(0, -0.08, 0);
		entity.move(MoverType.SELF, way);
		entity.setDeltaMovement(0, start.floats ? 0 : falling, 0);
		if (start.floats) entity.resetFallDistance();
		return start;
	}

	public float progress(double seconds) {
		return (float) Mth.clamp((seconds - from) / (to - from), 0, 1);
	}
}
