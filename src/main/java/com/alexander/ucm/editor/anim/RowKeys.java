package com.alexander.ucm.editor.anim;

import com.alexander.ucm.anim.AnimationMovement;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.editor.anim.Rows.Kind;
import com.alexander.ucm.editor.anim.Rows.Row;
import com.alexander.ucm.editor.anim.Rows.Spot;
import com.alexander.ucm.move.Fields;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.MoveParser;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

public final class RowKeys {
	private final Rows rows;

	public enum Place {
		ON, FREE, OUTSIDE, START, BROKEN
	}

	RowKeys(Rows rows) {
		this.rows = rows;
	}

	public float at(Spot spot, float time) {
		return rows.row(spot).keys().stream().filter(key -> Math.abs(key - time) < Clip.SAME_TIME).findFirst().orElse(Float.NaN);
	}

	public Place place(Spot spot, float time) {
		if (!Float.isNaN(at(spot, time))) return written(spot, time) == null ? Place.BROKEN : Place.ON;
		Row row = rows.row(spot);
		// an animation can end a little after the last time that can be written
		if (time < row.from() - Clip.SAME_TIME || time > row.to() + Clip.SAME_TIME) return Place.OUTSIDE;
		JsonElement keys = rows.get(spot, "keyframes");
		if (keys != null && !keys.isJsonObject()) return Place.BROKEN;
		if (spot.kind() != Kind.MOVEMENT) return Place.FREE;
		if (time - row.from() < Clip.SAME_TIME) return Place.START;
		return way(spot, time) == null ? Place.BROKEN : Place.FREE;
	}

	public boolean isStill(Spot spot) {
		return spot.kind() == Kind.HITBOXES && rows.row(spot).keys().isEmpty();
	}

	public boolean canChange(Spot spot, float time) {
		Place place = place(spot, time);
		return place == Place.ON || place == Place.FREE || isStill(spot);
	}

	@Nullable
	private String written(Spot spot, float time) {
		if (!(rows.get(spot, "keyframes") instanceof JsonObject keys)) return null;
		float at = at(spot, time);
		for (Map.Entry<String, JsonElement> key : keys.entrySet()) {
			boolean fits = key.getValue() instanceof JsonObject || spot.kind() == Kind.MOVEMENT && key.getValue() instanceof JsonArray;
			if (fits && Animations.isNumber(key.getKey()) && Float.parseFloat(key.getKey()) == at) return key.getKey();
		}
		return null;
	}

	// a movement keyframe that's just a list is its "to"
	@Nullable
	public JsonElement get(Spot spot, float time, String field) {
		String at = written(spot, time);
		if (at == null) return null;
		JsonElement key = rows.get(spot, "keyframes").getAsJsonObject().get(at);
		if (key instanceof JsonObject object) return object.get(field);
		return field.equals("to") ? key : null;
	}

	@Nullable
	public JsonElement written(Spot spot, float time, String field) {
		return isStill(spot) ? rows.get(spot, field) : get(spot, time, field);
	}

	public boolean set(Spot spot, float time, String field, @Nullable JsonElement value) {
		String at = written(spot, time);
		if (at == null) return false;
		JsonObject keys = rows.get(spot, "keyframes").getAsJsonObject().deepCopy();
		JsonElement key = keys.get(at);
		if (key instanceof JsonArray) {
			JsonObject full = new JsonObject();
			full.add("to", key);
			key = full;
		}
		JsonObject changed = key.getAsJsonObject();
		if (value == null) changed.remove(field);
		else changed.add(field, value);
		keys.add(at, keys.get(at) instanceof JsonArray && changed.size() == 1 ? changed.get("to") : changed);
		rows.set(spot, "keyframes", keys);
		return true;
	}

	@Nullable
	public Move.Area area(Spot hitbox, float time) {
		Row row = rows.row(hitbox);
		Move.Shape shape = Fields.enumOf(Move.Shape.class, row.name());
		if (shape == null) return null;
		Parser parser = new Parser(rows.file(), new ArrayList<>());
		Move.Area area = MoveParser.area(rows.preview(hitbox), shape, "", parser);
		if (row.point()) return area;
		List<Move.Key> keys = MoveParser.keys(rows.preview(hitbox), area, row.from(), row.to(), "", "", parser);
		return new Move.Sweep(area, keys).at(progress(row, time));
	}

	// forward, up, right
	@Nullable
	public Vec3 way(Spot movement, float time) {
		Row row = rows.row(movement);
		AnimationMovement kept = rows.movement(movement);
		Move.Movement read = kept != null ? kept.movement()
			: MoveParser.movement(rows.preview(movement), row.from(), row.to(), "", "", new Parser(rows.file(), new ArrayList<>()));
		if (read.keys().stream().anyMatch(key -> key.easing() == null)) return null;
		float progress = progress(row, time);
		// some easings don't start at 0
		return read.keys().stream().filter(key -> key.at() == progress).findFirst().map(Move.Spot::to).orElseGet(() -> read.at(progress));
	}

	private float progress(Row row, float time) {
		float key = at(row.spot(), time);
		return Mth.clamp(((Float.isNaN(key) ? time : key) - row.from()) / (row.to() - row.from()), 0, 1);
	}

	public float add(Spot spot, float time) {
		if (place(spot, time) != Place.FREE) return Float.NaN;
		JsonElement key = null;
		if (spot.kind() == Kind.HITBOXES) {
			Move.Area area = area(spot, time);
			if (area != null && Rows.uses(area.shape()).contains("keyframes")) key = full(spot, time, area);
		} else if (spot.kind() == Kind.MOVEMENT && rows.get(spot, "impulse") == null) {
			key = Rows.vector(way(spot, time));
		}
		if (key == null) return Float.NaN;
		float at = Rows.within(rows.row(spot), time);
		JsonObject keys = rows.get(spot, "keyframes") instanceof JsonObject old ? old.deepCopy() : new JsonObject();
		keys.add(Clip.number(at, 4).getAsString(), key);
		rows.set(spot, "keyframes", sorted(keys));
		return at;
	}

	private JsonObject full(Spot spot, float time, Move.Area area) {
		JsonObject key = numbers(area);
		float before = rows.row(spot).keys().stream().filter(at -> at < time).max(Comparator.naturalOrder()).orElse(time);
		JsonObject last = numbers(area(spot, before));
		key.asMap().replaceAll((field, number) -> number.equals(last.get(field)) ? Rows.keep(written(spot, before, field), number) : number);
		return key;
	}

	private static JsonObject numbers(Move.Area area) {
		JsonObject key = new JsonObject();
		// rounding must not end at 0, that doesn't load
		Vec3 size = area.size();
		if (area.shape() == Move.Shape.BOX) key.add("size", Rows.vector(new Vec3(Math.max(size.x, 0.001), Math.max(size.y, 0.001), Math.max(size.z, 0.001))));
		else key.add("range", Clip.number(Math.max(area.range(), 0.001F), 3));
		if (area.shape() == Move.Shape.ARC) {
			key.add("angle", Clip.number(Math.max(area.angle(), 0.001F), 3));
			key.add("height", Clip.number(area.height(), 3));
		}
		key.add("offset", Rows.vector(area.offset()));
		key.add("yaw", Clip.number(area.yaw(), 3));
		return key;
	}

	static JsonObject sorted(JsonObject keys) {
		JsonObject sorted = new JsonObject();
		keys.entrySet().stream()
			.sorted(Comparator.comparingDouble(key -> Animations.isNumber(key.getKey()) ? Float.parseFloat(key.getKey()) : Double.MAX_VALUE))
			.forEach(key -> sorted.add(key.getKey(), key.getValue()));
		return sorted;
	}

	public float move(Spot spot, float from, float to, boolean fine) {
		String key = written(spot, from);
		if (key == null) return Float.NaN;
		Row row = rows.row(spot);
		float was = Float.parseFloat(key), step = fine ? Rows.FINE : Rows.SNAP;
		float low = Rows.within(row, spot.kind() == Kind.MOVEMENT ? row.from() + step : row.from()), high = Rows.within(row, row.to());
		float at = Rows.free(Mth.clamp(rows.snap(to, fine), low, high), was, step, low, high, row.keys().stream().filter(other -> other != was).toList());
		if (Float.isNaN(at) || at == was) return was;
		JsonObject keys = rows.get(spot, "keyframes").getAsJsonObject().deepCopy();
		keys.add(Clip.number(at, 4).getAsString(), keys.remove(key));
		rows.set(spot, "keyframes", sorted(keys));
		return at;
	}

	public boolean remove(Spot spot, float time) {
		String key = written(spot, time);
		if (key == null) return false;
		JsonObject row = rows.copy(spot), keys = row.getAsJsonObject("keyframes");
		JsonElement removed = keys.remove(key);
		if (keys.isEmpty()) {
			row.remove("keyframes");
			// without keys a hitbox stays where the last one had it
			if (removed instanceof JsonObject area && spot.kind() == Kind.HITBOXES) {
				Stream.of("range", "angle", "size", "offset", "yaw", "height").filter(area::has).forEach(field -> row.add(field, area.get(field)));
			}
		}
		rows.edit(() -> rows.put(spot, row));
		return true;
	}
}
