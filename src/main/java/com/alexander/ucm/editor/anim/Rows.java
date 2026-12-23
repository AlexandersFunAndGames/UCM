package com.alexander.ucm.editor.anim;

import com.alexander.ucm.anim.Animations;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class Rows extends Draft {
	private static final float SNAP = 0.025F, FINE = 0.001F;

	public enum Kind {
		EVENTS(0, "{}"),
		TICKS(0.25F, "{\"actions\": []}"),
		HITBOXES(0.15F, "{\"shape\": \"arc\", \"range\": 3, \"angle\": 90, \"actions\": [{\"type\": \"attack\", \"attacker\": \"$this\", \"target\": \"$target\"}]}"),
		MOVEMENT(0.25F, "{}"),
		WINDOWS(Float.MAX_VALUE, "{}"),
		STOPS(Float.MAX_VALUE, "{\"input\": \"use\"}"),
		SKIPS(0.5F, "{\"when\": \"land\"}"),
		CARRY(0.25F, "{}");

		private final String key = name().toLowerCase(Locale.ROOT);
		private final float length;
		private final String fresh;

		Kind(float length, String fresh) {
			this.length = length;
			this.fresh = fresh;
		}

		private boolean named() {
			return this == EVENTS || this == WINDOWS;
		}

		private boolean open() {
			return this == WINDOWS || this == STOPS;
		}
	}

	public record Spot(Kind kind, String at) {
	}

	public record Row(Spot spot, float from, float to, boolean point, List<Float> keys, String name) {
	}

	private final String name;
	private float length;
	private float end;
	private List<Row> rows;

	public Rows(ResourceLocation file, String name, JsonObject json, float length) {
		super(file, json);
		this.name = name;
		length(length);
	}

	public String name() {
		return name;
	}

	public ResourceLocation animation() {
		return file().withPath(Animations.path(name));
	}

	public Rows copy(ResourceLocation file, String as) {
		Rows copy = new Rows(file, as, json, length);
		copy.saved(new JsonObject());
		return copy;
	}

	public void length(float length) {
		if (rows != null && length == this.length) return;
		this.length = length;
		end = Clip.rounded(length);
		if (end > length) end = Clip.rounded(end - 0.0001F);
		compile();
	}

	@Override
	protected void compile() {
		rows = new ArrayList<>();
		for (Kind kind : Kind.values()) {
			entries(json, kind).forEach((at, entry) -> {
				Row row = read(new Spot(kind, at), entry);
				if (row != null) rows.add(row);
			});
		}
	}

	public List<Row> rows() {
		return rows;
	}

	@Nullable
	public Row row(Spot spot) {
		return rows.stream().filter(row -> row.spot.equals(spot)).findFirst().orElse(null);
	}

	private static Map<String, JsonElement> entries(JsonObject json, Kind kind) {
		JsonElement all = json.get(kind.key);
		if (all == null) return Map.of();
		if (kind.named()) return all instanceof JsonObject object ? object.asMap() : Map.of();
		Map<String, JsonElement> entries = new LinkedHashMap<>();
		for (JsonElement entry : all instanceof JsonArray list ? list : List.of(all)) entries.put(String.valueOf(entries.size()), entry);
		return entries;
	}

	@Nullable
	private Row read(Spot spot, JsonElement json) {
		if (spot.kind == Kind.EVENTS) {
			if (!Animations.isNumber(spot.at)) return null;
			float time = Float.parseFloat(spot.at);
			return new Row(spot, time, time, true, List.of(), "");
		}
		if (!(json instanceof JsonObject object) || !(object.get("from") instanceof JsonPrimitive start) || !start.isNumber()) return null;
		String name = switch (spot.kind) {
			case WINDOWS -> spot.at;
			case STOPS -> text(object, "input");
			case HITBOXES -> text(object, "shape");
			default -> "";
		};
		float from = start.getAsFloat();
		boolean thrown = spot.kind == Kind.HITBOXES && name.equals("thrown");
		float to = thrown ? from : object.get("to") instanceof JsonPrimitive p && p.isNumber() ? p.getAsFloat() : length;
		List<Float> keys = object.get("keyframes") instanceof JsonObject frames ? frames.keySet().stream().filter(Animations::isNumber).map(Float::parseFloat).sorted().toList() : List.of();
		return new Row(spot, from, to, thrown, keys, name);
	}

	private static String text(JsonObject object, String key) {
		return object.get(key) instanceof JsonPrimitive p ? p.getAsString() : "";
	}

	@Nullable
	public Spot add(Kind kind, float time) {
		// adding to a broken one would throw it away
		if (kind.named() && json.has(kind.key) && !json.get(kind.key).isJsonObject()) return null;
		if (kind == Kind.EVENTS) return event(time, new JsonArray());
		float from = Clip.rounded(Math.max(0, Math.min(time, end - SNAP)));
		if (kind == Kind.MOVEMENT) from = gap(from);
		float to = Math.min(from + kind.length, ceiling(kind, from));
		if (Clip.rounded(to - from) < SNAP) return null;
		JsonObject row = new JsonObject();
		row.add("from", Clip.number(from, 4));
		if (!kind.open()) row.add("to", Clip.number(to, 4));
		row.asMap().putAll(JsonParser.parseString(kind.fresh).getAsJsonObject().asMap());
		if (kind == Kind.MOVEMENT) {
			JsonObject keys = new JsonObject();
			keys.add(row.get("to").getAsString(), JsonParser.parseString("[1, 0, 0]"));
			row.add("keyframes", keys);
		}
		return append(kind, "combo", "window", row);
	}

	@Nullable
	public Spot duplicate(Spot spot) {
		Row row = row(spot);
		JsonElement copy = entries(json, spot.kind).get(spot.at).deepCopy();
		if (spot.kind == Kind.EVENTS) return event(row.from, copy);
		if (spot.kind == Kind.MOVEMENT) {
			float from = gap(row.to), to = Math.min(from + row.to - row.from, ceiling(spot.kind, from));
			if (Clip.rounded(to - from) < SNAP) return null;
			place(row, copy.getAsJsonObject(), Clip.rounded(from), Clip.rounded(to));
		}
		return append(spot.kind, spot.at, spot.at.replaceFirst("_\\d+$", ""), copy);
	}

	@Nullable
	private Spot event(float time, JsonElement actions) {
		time = Math.min(time, end);
		float at = free(time, time, SNAP, null);
		if (Float.isNaN(at)) return null;
		Spot spot = new Spot(Kind.EVENTS, Clip.number(at, 4).getAsString());
		edit(() -> put(spot, actions));
		return spot;
	}

	private Spot append(Kind kind, String name, String more, JsonElement row) {
		Map<String, JsonElement> taken = entries(json, kind);
		String at = String.valueOf(taken.size());
		if (kind == Kind.WINDOWS) {
			at = name;
			for (int i = 2; taken.containsKey(at); i++) at = more + "_" + i;
		}
		Spot spot = new Spot(kind, at);
		edit(() -> put(spot, row));
		return spot;
	}

	private void put(Spot spot, JsonElement entry) {
		if (spot.kind.named()) {
			if (!json.has(spot.kind.key)) json.add(spot.kind.key, new JsonObject());
			json.getAsJsonObject(spot.kind.key).add(spot.at, entry);
			return;
		}
		JsonArray list = list(spot.kind);
		int index = Integer.parseInt(spot.at);
		if (index < list.size()) list.set(index, entry);
		else list.add(entry);
	}

	private JsonArray list(Kind kind) {
		if (json.get(kind.key) instanceof JsonArray list) return list;
		JsonArray list = new JsonArray();
		if (json.has(kind.key)) list.add(json.get(kind.key));
		json.add(kind.key, list);
		return list;
	}

	public void remove(Spot spot) {
		edit(() -> {
			boolean empty;
			if (spot.kind.named()) {
				JsonObject all = json.getAsJsonObject(spot.kind.key);
				all.remove(spot.at);
				empty = all.isEmpty();
			} else {
				JsonArray list = list(spot.kind);
				list.remove(Integer.parseInt(spot.at));
				empty = list.isEmpty();
			}
			if (empty) json.remove(spot.kind.key);
		});
	}

	public Spot move(Spot spot, float time, boolean fine) {
		Row row = row(spot);
		time = snap(time, fine);
		if (spot.kind == Kind.EVENTS) {
			float at = free(Mth.clamp(time, 0, end), row.from, fine ? FINE : SNAP, row);
			if (Float.isNaN(at) || at == row.from) return spot;
			Spot moved = new Spot(Kind.EVENTS, Clip.number(at, 4).getAsString());
			edit(() -> put(moved, json.getAsJsonObject(Kind.EVENTS.key).remove(spot.at)));
			return moved;
		}
		float size = row.to - row.from, high = ceiling(spot.kind, row.to);
		float from = Math.max(floor(spot.kind, row.from), Math.min(time, high - size));
		change(row, from, Math.min(from + size, high));
		return spot;
	}

	public void moveStart(Spot spot, float time, boolean fine) {
		Row row = row(spot);
		float to = Math.min(row.to, end);
		change(row, Math.max(floor(spot.kind, row.from), Math.min(snap(time, fine), to - SNAP)), to);
	}

	public void moveEnd(Spot spot, float time, boolean fine) {
		Row row = row(spot);
		change(row, row.from, Math.min(ceiling(spot.kind, row.to), Math.max(snap(time, fine), row.from + SNAP)));
	}

	private void change(Row row, float from, float to) {
		edit(() -> {
			JsonElement old = entries(beforeDrag(), row.spot.kind).get(row.spot.at);
			Row was = old == null ? null : read(row.spot, old);
			if (was == null) old = entries(json, row.spot.kind).get(row.spot.at);
			JsonObject moved = old.getAsJsonObject().deepCopy();
			place(was == null ? row : was, moved, Clip.rounded(from), Clip.rounded(to));
			put(row.spot, moved);
		});
	}

	private void place(Row was, JsonObject row, float from, float to) {
		row.add("from", Clip.number(from, 4));
		if (was.spot.kind.open() && to >= end) {
			row.remove("to");
		} else if (!was.point) {
			row.add("to", Clip.number(to, 4));
			if (was.spot.kind == Kind.WINDOWS) row.remove("linger");
		}
		if (from == was.from && to == was.to || !(row.get("keyframes") instanceof JsonObject keys)) return;
		float scale = was.to > was.from ? (to - from) / (was.to - was.from) : 1;
		JsonObject moved = new JsonObject();
		keys.entrySet().forEach(key -> {
			String time = key.getKey();
			moved.add(Animations.isNumber(time) ? Clip.number(from + (Float.parseFloat(time) - was.from) * scale, 4).getAsString() : time, key.getValue());
		});
		row.add("keyframes", moved);
	}

	@Nullable
	public JsonElement get(Spot spot, String key) {
		return spot.kind != Kind.EVENTS && entries(json, spot.kind).get(spot.at) instanceof JsonObject row ? row.get(key) : null;
	}

	public void set(Spot spot, String key, @Nullable JsonElement value) {
		JsonObject row = entries(json, spot.kind).get(spot.at).getAsJsonObject().deepCopy();
		if (value == null) row.remove(key);
		else row.add(key, value);
		edit(() -> put(spot, row));
	}

	@Nullable
	public JsonElement actions(Spot spot) {
		return spot.kind == Kind.EVENTS ? entries(json, spot.kind).get(spot.at) : get(spot, "actions");
	}

	public void actions(Spot spot, JsonElement actions) {
		if (spot.kind == Kind.EVENTS) edit(() -> put(spot, actions));
		else set(spot, "actions", actions);
	}

	private float snap(float time, boolean fine) {
		float step = fine ? FINE : SNAP, near = Math.round(time / step) * step;
		return Math.abs(end - time) < Math.abs(near - time) ? end : near;
	}

	private float free(float time, float side, float step, @Nullable Row self) {
		float way = side < time ? -step : step;
		for (int i = 0; i * step <= end; i++) {
			for (float each : new float[]{time + i * way, time - i * way}) {
				float at = Clip.rounded(each);
				if (at >= 0 && at <= end && rows.stream().noneMatch(row -> row != self && row.spot.kind == Kind.EVENTS && Math.abs(row.from - at) < Clip.SAME_TIME)) return at;
			}
		}
		return Float.NaN;
	}

	private float gap(float time) {
		for (Row row : rows.stream().filter(row -> row.spot.kind == Kind.MOVEMENT).sorted(Comparator.comparing(Row::from)).toList()) {
			if (Clip.rounded(row.from - time) >= SNAP) break;
			time = Math.max(time, row.to);
		}
		return time;
	}

	private float floor(Kind kind, float from) {
		float low = 0;
		for (Row row : rows) {
			if (kind == Kind.MOVEMENT && row.spot.kind == kind && row.to <= from) low = Math.max(low, row.to);
		}
		return low;
	}

	private float ceiling(Kind kind, float to) {
		float high = end;
		for (Row row : rows) {
			if (kind == Kind.MOVEMENT && row.spot.kind == kind && row.from >= to) high = Math.min(high, row.from);
		}
		return high;
	}
}
