package com.alexander.ucm.anim;

import com.alexander.ucm.move.Fields;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.MoveParser;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record HitboxRow(Where where, int index, float from, float to, Move.Hit hit, boolean allies, boolean throughWalls) {
	static final Set<String> KEYS = Set.of("from", "to", "shape", "range", "angle", "size", "offset", "yaw", "height", "keyframes",
		"hand", "part", "speed", "width", "pierce", "returns", "recall", "spin", "tilt", "allies", "through_walls", "target", "actions");

	public static Map<ResourceLocation, List<HitboxRow>> load(Map<ResourceLocation, JsonElement> files, Map<Where, Animation> spots) {
		return AnimationRows.load(files, spots, "hitboxes", HitboxRow::parseAll);
	}

	static List<HitboxRow> parseAll(Animation animation, JsonElement json, Where at, Parser parser, List<LoadError> errors) {
		List<HitboxRow> rows = new ArrayList<>();
		List<JsonElement> list = list(json);
		for (int i = 0; i < list.size(); i++) {
			HitboxRow row = parse(animation, list.get(i), i, json instanceof JsonArray ? at.index(i) : at, parser, errors);
			if (row != null) rows.add(row);
		}
		return List.copyOf(rows);
	}

	static List<JsonElement> list(JsonElement json) {
		return json instanceof JsonArray array ? array.asList() : List.of(json);
	}

	@Nullable
	public static HitboxRow parse(Animation animation, JsonElement json, int index, Where where, Parser parser, List<LoadError> errors) {
		if (!(json instanceof JsonObject object)) return parser.fail(where,
			"expected a hitbox like {\"from\": 0.25, \"to\": 0.4, \"shape\": \"sphere\", \"range\": 3, \"actions\": []}");
		int before = errors.size();
		String at = where.path() + ".";
		Fields.unknownKeys(object, KEYS, at, parser);
		Move.Shape shape = object.get("shape") instanceof JsonPrimitive p && p.isString() ? Fields.enumOf(Move.Shape.class, p.getAsString()) : null;
		if (shape == null)
			parser.fail(where.child("shape"), object.has("shape") ? "expected \"sphere\", \"arc\", \"box\", \"blade\" or \"thrown\"" : "missing \"shape\"");
		boolean flies = shape == Move.Shape.THROWN;
		float from = AnimationRows.time(object, "from", animation, where, parser);
		float to = flies ? from : AnimationRows.time(object, "to", animation, where, parser);
		if (from >= to && !flies) parser.fail(where.child("to"), "has to be above \"from\"");
		InteractionHand hand = MoveParser.hand(object, at, parser);
		float[] part = part(object, where.child("part"), parser);
		if (shape == Move.Shape.BLADE) {
			MoveParser.bladeKeys(object, at, parser);
		} else if (shape != null) {
			if (object.has("hand") && !flies) parser.fail(where.child("hand"), "only blade hits use hand");
			if (object.has("part")) parser.fail(where.child("part"), "only blade hits use part");
		}
		Move.Area area = MoveParser.area(object, shape, at, parser);
		if (flies) MoveParser.thrownKeys(object, "to", area, at, parser);
		Move.Thrown thrown = MoveParser.thrown(object, shape, at, parser);
		float start = from < to ? from : 0, end = from < to ? to : animation.length();
		List<Move.Key> keys = MoveParser.keys(object, area, start, end,
			"seconds into the animation, " + start + " to " + end + (from < to ? " like the hitbox" : ""), at, parser);
		boolean allies = Fields.flag(object, "allies", false, at, parser), throughWalls = Fields.flag(object, "through_walls", false, at, parser);
		return errors.size() == before
			? new HitboxRow(where, index, from, to, Move.Hit.shape(hand, area, keys, part[0], part[1], thrown), allies, throughWalls)
			: null;
	}

	private static float[] part(JsonObject object, Where where, Parser parser) {
		if (!object.has("part")) return new float[]{0, 1};
		if (object.get("part") instanceof JsonArray array && array.size() == 2
			&& array.get(0) instanceof JsonPrimitive a && a.isNumber() && array.get(1) instanceof JsonPrimitive b && b.isNumber()) {
			float from = a.getAsFloat(), to = b.getAsFloat();
			if (from >= 0 && from < to && to <= 1) return new float[]{from, to};
		}
		parser.fail(where, "expected the part of the reach it covers, like [0.5, 1]");
		return new float[]{0, 1};
	}

	public boolean blade() {
		return hit.area().shape() == Move.Shape.BLADE;
	}

	public boolean leaves(Pass pass) {
		return hit.thrown() != null && from > pass.from() && from <= pass.to();
	}

	public boolean out(Pass pass) {
		// a jump starts just before its target, a row ending there is already over
		return Math.max(pass.from(), from) < Math.min(pass.to(), to) - 1e-5;
	}

	public float progress(float time) {
		return from < to ? Mth.clamp((time - from) / (to - from), 0, 1) : 0;
	}

	public List<Move.Area> path(Pass pass) {
		if (!out(pass)) return List.of();
		double length = to - from;
		return hit.path((float) ((Math.max(pass.from(), from) - from) / length), (float) ((Math.min(pass.to(), to) - from) / length));
	}

	boolean canTarget(Player player, LivingEntity entity) {
		return allies ? Hits.targetable(player, entity) : Hits.canTarget(player, entity);
	}

	public boolean canHit(LivingEntity self, LivingEntity entity) {
		return (allies || !Hits.allied(self, entity)) && (throughWalls || Hits.seen(self, entity));
	}
}
