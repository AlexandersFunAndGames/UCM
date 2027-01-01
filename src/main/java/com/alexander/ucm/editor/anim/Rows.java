package com.alexander.ucm.editor.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationCamera;
import com.alexander.ucm.anim.AnimationCarry;
import com.alexander.ucm.anim.AnimationContact;
import com.alexander.ucm.anim.AnimationMovement;
import com.alexander.ucm.anim.AnimationSkip;
import com.alexander.ucm.anim.AnimationValues;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.anim.Pass;
import com.alexander.ucm.anim.PlayRows;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.MoveParser;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

// unknown keys and mistakes are kept for the server to report
public final class Rows extends Draft {
	static final float SNAP = 0.025F, FINE = 0.001F;
	// event times contain a dot
	private static final Pattern NAMED = Pattern.compile("\\.(.+?)(?=$|\\[|\\.\\D)(.*)");
	private static final Pattern LISTED = Pattern.compile("(?:\\[(\\d+)])?(?:\\.(.+))?");

	// timeline order
	public enum Kind {
		EVENTS(0, "{}"),
		EFFECTS(0, "{\"time\": 0, \"effect\": \"\"}"),
		TICKS(0.25F, "{\"actions\": []}"),
		HITBOXES(0.15F, "{\"shape\": \"arc\", \"range\": 3, \"angle\": 90, "
			+ "\"actions\": [{\"type\": \"attack\", \"attacker\": \"$this\", \"target\": \"$target\"}]}"),
		CONTACTS(0.25F, "{\"effect\": \"\"}"),
		MOVEMENT(0.25F, "{}"),
		WINDOWS(Float.MAX_VALUE, "{}"),
		STOPS(Float.MAX_VALUE, "{\"input\": \"use\"}"),
		SKIPS(0.5F, "{\"when\": \"land\"}"),
		CARRY(0.25F, "{}"),
		CAMERA(0, "{}");

		private final String key = name().toLowerCase(Locale.ROOT);
		private final float length;
		private final String fresh;

		Kind(float length, String fresh) {
			this.length = length;
			this.fresh = fresh;
		}

		// rows at one "time" in a list
		private boolean point() {
			return this == EFFECTS || this == CAMERA;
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

	public record Copied(Row row, JsonElement entry) {
	}

	public record At(@Nullable Spot spot, String path) {
	}

	public record Sound(ResourceLocation sound, float volume, float pitch) {
	}

	public record Effect(ResourceLocation effect, Map<String, Float> values) {
	}

	private final String name;
	private float length;
	// 4 digit rounding must not pass the length
	private float end;
	private List<Row> rows;
	@Nullable
	private Map<Spot, HitboxRow> hitboxes;
	@Nullable
	private List<AnimationMovement> movements;
	@Nullable
	private List<AnimationCamera> cameras;
	@Nullable
	private Walk walk;
	private boolean walkSkips;
	private Map<Integer, Float> walkMoments = Map.of();
	@Nullable
	private List<AnimationSkip> skips;
	@Nullable
	private Map<String, Float> defaults;
	@Nullable
	private JsonObject preview;
	@Nullable
	private Map<String, Boolean> poses;
	private final RowKeys keys = new RowKeys(this);

	public Rows(ResourceLocation file, String name, JsonObject json, float length) {
		super(file, json);
		this.name = name;
		length(length);
	}

	public String name() {
		return name;
	}

	public RowKeys keys() {
		return keys;
	}

	public Map<String, Boolean> poses() {
		if (poses == null) poses = Animations.poses(json, new Where(file(), "ucm").child(name), new ArrayList<>());
		return poses;
	}

	// null follows the animation's own switch again
	public void pose(String bone, @Nullable String mode) {
		edit(() -> {
			JsonObject bones = json.get("poses") instanceof JsonObject object ? object : new JsonObject();
			if (mode == null) bones.remove(bone);
			else bones.addProperty(bone, mode);
			if (bones.isEmpty()) json.remove("poses");
			else json.add("poses", bones);
		});
	}

	public ResourceLocation animation() {
		return file().withPath(Animations.path(name));
	}

	public Rows copy(ResourceLocation file, String as) {
		Rows copy = new Rows(file, as, json, length);
		copy.saved(new JsonObject());
		return copy;
	}

	public float length() {
		return length;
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
		hitboxes = null;
		movements = null;
		cameras = null;
		walk = null;
		skips = null;
		defaults = null;
		preview = null;
		poses = null;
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

	// what a preview hears going from one time to the next, seconds since it started playing
	public List<Sound> sounds(Animation.Loop loop, double from, double to) {
		List<Sound> sounds = new ArrayList<>();
		crossed(Kind.EVENTS, loop, from, to, actions -> blocks(actions, "play_sound").forEach(block -> {
			ResourceLocation sound = ResourceLocation.tryParse(text(block, "sound"));
			float volume = fixed(block, "volume"), pitch = fixed(block, "pitch");
			if (sound != null && !sound.getPath().isEmpty() && volume > 0 && pitch > 0) sounds.add(new Sound(sound, volume, pitch));
		}));
		return sounds;
	}

	// same for the effects, from the fx rows and the blocks that play on the one animating
	public List<Effect> effects(Animation.Loop loop, double from, double to) {
		List<Effect> effects = new ArrayList<>();
		crossed(Kind.EFFECTS, loop, from, to, row -> addEffect((JsonObject) row, effects));
		crossed(Kind.EVENTS, loop, from, to, actions -> blocks(actions, "play_effect")
			.filter(block -> !block.has("at") || text(block, "at").equals("$this"))
			.forEach(block -> addEffect(block, effects)));
		return effects;
	}

	private void crossed(Kind kind, Animation.Loop loop, double from, double to, Consumer<JsonElement> then) {
		List<Row> crossed = rows.stream().filter(row -> row.spot.kind == kind && row.from <= length)
			.sorted(Comparator.comparing(Row::from)).toList();
		for (Pass pass : Pass.between(timed().with(loop), from, to)) {
			for (Row row : crossed) {
				if (row.from > pass.from() && row.from <= pass.to()) then.accept(entries(json, kind).get(row.spot.at));
			}
		}
	}

	// only blocks that sit right in the row, the rest needs the game to work out
	private static Stream<JsonObject> blocks(JsonElement actions, String type) {
		return (actions instanceof JsonArray list ? list.asList() : List.of(actions)).stream()
			.filter(action -> action instanceof JsonObject block && text(block, "type").equals(type)).map(JsonElement::getAsJsonObject);
	}

	// a value worked out in game keeps the effect's own
	private void addEffect(JsonObject json, List<Effect> effects) {
		ResourceLocation effect = Parser.id(text(json, "effect"), animation().getNamespace());
		if (effect == null || effect.getPath().isEmpty()) return;
		Map<String, Float> values = new LinkedHashMap<>();
		if (json.get("values") instanceof JsonObject given) {
			given.entrySet().forEach(value -> {
				if (value.getValue() instanceof JsonPrimitive p && !p.isString()) {
					values.put(value.getKey(), p.isBoolean() ? p.getAsBoolean() ? 1 : 0 : p.getAsFloat());
				}
			});
		}
		effects.add(new Effect(effect, values));
	}

	// 1 when left out like the block, 0 when it isn't a plain number
	private static float fixed(JsonObject block, String key) {
		JsonElement value = block.get(key);
		if (value == null) return 1;
		return value instanceof JsonPrimitive p && p.isNumber() ? p.getAsFloat() : 0;
	}

	@Nullable
	public Row row(Spot spot) {
		return rows.stream().filter(row -> row.spot.equals(spot)).findFirst().orElse(null);
	}

	public Map<Spot, HitboxRow> hitboxes() {
		if (hitboxes != null) return hitboxes;
		hitboxes = new LinkedHashMap<>();
		List<LoadError> errors = new ArrayList<>();
		entries(preview(), Kind.HITBOXES).forEach((at, entry) -> {
			Spot spot = new Spot(Kind.HITBOXES, at);
			HitboxRow row = HitboxRow.parse(timed(), entry, Integer.parseInt(at), where(spot), new Parser(file(), errors), errors);
			if (row != null) hitboxes.put(spot, row);
		});
		return hitboxes;
	}

	@Nullable
	public HitboxRow hitbox(Spot spot) {
		return hitboxes().get(spot);
	}

	private List<AnimationMovement> movements() {
		if (movements != null) return movements;
		List<LoadError> errors = new ArrayList<>();
		JsonElement all = preview().get(Kind.MOVEMENT.key);
		movements = all == null ? List.of() : AnimationMovement.parse(timed(), all, where(Kind.MOVEMENT), new Parser(file(), errors), errors);
		return movements;
	}

	public List<AnimationContact> contacts() {
		List<LoadError> errors = new ArrayList<>();
		JsonElement all = preview().get(Kind.CONTACTS.key);
		return all == null ? List.of() : AnimationContact.parse(timed(), all, where(Kind.CONTACTS), new Parser(file(), errors), errors, (row, where) -> {});
	}

	// like in game, one bad camera key drops them all
	public List<AnimationCamera> cameras() {
		if (cameras != null) return cameras;
		List<LoadError> errors = new ArrayList<>();
		JsonElement all = preview().get(Kind.CAMERA.key);
		cameras = all == null ? List.of() : AnimationCamera.parse(timed(), all, where(Kind.CAMERA), new Parser(file(), errors), errors);
		return cameras;
	}

	@Nullable
	public AnimationMovement movement(Spot spot) {
		return movements().stream().filter(row -> row.where().equals(where(spot))).findFirst().orElse(null);
	}

	public Walk walk() {
		return walk(true, Map.of());
	}

	// skips is false to play every part in full
	public Walk walk(boolean skips, Map<Integer, Float> moments) {
		if (walk == null || walkSkips != skips || !walkMoments.equals(moments)) walk = walk(Vec3.ZERO, Walk.STANDING, 1, skips, moments);
		walkSkips = skips;
		walkMoments = moments;
		return walk;
	}

	public Walk walk(Vec3 at, Vec3 speed, float playSpeed, boolean skips, Map<Integer, Float> moments) {
		return Walk.of(length, movements(), skips ? skips() : List.of(), moments, at, speed, playSpeed / 20);
	}

	public List<AnimationSkip> skips() {
		if (skips != null) return skips;
		List<LoadError> errors = new ArrayList<>();
		JsonElement all = preview().get(Kind.SKIPS.key);
		skips = all == null ? List.of() : AnimationSkip.parse(timed(), all, where(Kind.SKIPS), new Parser(file(), errors), errors);
		return skips;
	}

	public List<AnimationCarry> carries() {
		List<LoadError> errors = new ArrayList<>();
		JsonElement all = preview().get(Kind.CARRY.key);
		return all == null ? List.of() : AnimationCarry.parse(timed(), all, where(Kind.CARRY), new Parser(file(), errors), errors);
	}

	public Vec3 pushTo(Spot spot, Vec3 to, Walk walk) {
		AnimationMovement row = movement(spot);
		Move.Movement was = row.movement();
		Vec3 now = walk.landing(row);
		boolean air = now.y > 0;
		Move.Movement extra = new Move.Movement(was.impulse().add(1, air ? 1 : 0, 1), was.keys(), was.reset(), was.body(), was.input(), was.turn(), was.aim());
		AnimationMovement more = new AnimationMovement(row.where(), row.from(), row.to(), extra);
		Vec3 step = Walk.of(length, movements().stream().map(each -> each == row ? more : each).toList(), walk.rows(), walk.moments(), walk.spots().getFirst(), walk.before(), walk.step()).landing(more).subtract(now);
		// the next row can start in the same tick
		if (step.x == 0) return was.impulse();
		// at height 0 it counts as grounded and never gets up again
		double up = air ? (Math.max(to.y, Math.min(now.y, 0.05)) - now.y) / step.y : 0;
		Vec3 impulse = was.impulse();
		return new Vec3(limited(impulse.x + (to.x - now.x) / step.x), limited(impulse.y + up), limited(impulse.z + (to.z - now.z) / step.z));
	}

	private static double limited(double push) {
		return Mth.clamp(push, -MoveParser.MAX_IMPULSE, MoveParser.MAX_IMPULSE);
	}

	// the parsers only read the length
	private Animation timed() {
		return new Animation(animation(), length, Animation.Loop.ONCE, false, Map.of(), null, false, false, null, Map.of());
	}

	private Where where(Kind kind) {
		return new Where(file(), "ucm").child(name).child(kind.key);
	}

	private Where where(Spot spot) {
		return json.get(spot.kind.key) instanceof JsonArray ? where(spot.kind).index(Integer.parseInt(spot.at)) : where(spot.kind);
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
		if (spot.kind.point()) {
			if (!(json instanceof JsonObject object) || !(object.get("time") instanceof JsonPrimitive p) || !p.isNumber()) return null;
			return new Row(spot, p.getAsFloat(), p.getAsFloat(), true, List.of(), text(object, "effect"));
		}
		if (!(json instanceof JsonObject object) || !(object.get("from") instanceof JsonPrimitive start) || !start.isNumber()) return null;
		String name = switch (spot.kind) {
			case WINDOWS -> spot.at;
			case STOPS -> text(object, "input");
			case HITBOXES -> text(object, "shape");
			case CONTACTS -> text(object, "effect");
			default -> "";
		};
		float from = start.getAsFloat();
		boolean thrown = spot.kind == Kind.HITBOXES && name.equals("thrown");
		float to = thrown ? from : object.get("to") instanceof JsonPrimitive p && p.isNumber() ? p.getAsFloat() : length;
		List<Float> keys = object.get("keyframes") instanceof JsonObject frames
			? frames.keySet().stream().filter(Animations::isNumber).map(Float::parseFloat).sorted().toList()
			: List.of();
		return new Row(spot, from, to, thrown, keys, name);
	}

	private static String text(JsonObject object, String key) {
		return object.get(key) instanceof JsonPrimitive p ? p.getAsString() : "";
	}

	@Nullable
	public Spot add(Kind kind, float time) {
		// adding to a broken one would throw it away
		if (kind.named() && json.has(kind.key) && !json.get(kind.key).isJsonObject() || full(kind)) return null;
		if (kind == Kind.EVENTS) return event(time, new JsonArray());
		if (kind.point()) return point(kind, time, JsonParser.parseString(kind.fresh).getAsJsonObject());
		float from = start(time);
		if (kind == Kind.MOVEMENT) from = gap(from);
		float to = Math.min(from + kind.length, ceiling(kind, from));
		if (Clip.rounded(to - from) < SNAP) return null;
		JsonObject row = new JsonObject();
		row.add("from", Clip.number(from, 4));
		if (!kind.open()) row.add("to", Clip.number(to, 4));
		row.asMap().putAll(JsonParser.parseString(kind.fresh).getAsJsonObject().asMap());
		if (kind == Kind.MOVEMENT) row.add("keyframes", ahead(to));
		return append(kind, "combo", "window", row);
	}

	// the loader takes no more
	public boolean full(Kind kind) {
		return kind == Kind.CONTACTS && entries(json, kind).size() >= AnimationContact.MAX_ROWS;
	}

	private float start(float time) {
		return Clip.rounded(Math.max(0, Math.min(time, end - SNAP)));
	}

	private static JsonObject ahead(float time) {
		JsonObject keys = new JsonObject();
		keys.add(Clip.number(time, 4).getAsString(), vector(new Vec3(1, 0, 0)));
		return keys;
	}

	@Nullable
	public Spot duplicate(Spot spot) {
		if (full(spot.kind)) return null;
		Row row = row(spot);
		JsonElement copy = entries(json, spot.kind).get(spot.at).deepCopy();
		if (spot.kind == Kind.EVENTS) return event(row.from, copy);
		if (spot.kind.point()) return point(spot.kind, row.from, copy.getAsJsonObject());
		if (spot.kind == Kind.MOVEMENT) {
			float from = gap(row.to), to = Math.min(from + row.to - row.from, ceiling(spot.kind, from));
			if (Clip.rounded(to - from) < SNAP) return null;
			place(row, copy.getAsJsonObject(), Clip.rounded(from), Clip.rounded(to));
		}
		return append(spot.kind, spot.at, spot.at.replaceFirst("_\\d+$", ""), copy);
	}

	public Copied copied(Spot spot) {
		return new Copied(row(spot), entries(json, spot.kind).get(spot.at).deepCopy());
	}

	// can come from another animation, so it has to fit this one
	@Nullable
	public Spot paste(Copied copied, float time) {
		Row was = copied.row;
		Kind kind = was.spot.kind;
		if (kind.named() && json.has(kind.key) && !json.get(kind.key).isJsonObject() || full(kind)) return null;
		JsonElement entry = copied.entry.deepCopy();
		if (kind == Kind.EVENTS) return event(time, entry);
		JsonObject row = entry.getAsJsonObject();
		if (kind.point()) return point(kind, time, row);
		String name = was.spot.at, more = name.replaceFirst("_\\d+$", "");
		if (was.point) {
			row.add("from", Clip.number(start(time), 4));
			return append(kind, name, more, row);
		}
		boolean open = kind.open() && !row.has("to");
		float size = open ? 0 : was.to - was.from;
		float from = Clip.rounded(Math.max(0, Math.min(Math.min(time, end - size), end - SNAP)));
		if (kind == Kind.MOVEMENT) from = gap(from);
		float to = open ? end : Math.min(from + size, ceiling(kind, from));
		if (Clip.rounded(to - from) < SNAP) return null;
		place(was, row, from, Clip.rounded(to));
		return append(kind, name, more, row);
	}

	@Nullable
	private Spot event(float time, JsonElement actions) {
		time = Math.min(time, end);
		float at = free(time, time, SNAP, 0, end, times(Kind.EVENTS, null));
		if (Float.isNaN(at)) return null;
		Spot spot = new Spot(Kind.EVENTS, Clip.number(at, 4).getAsString());
		edit(() -> put(spot, actions));
		return spot;
	}

	@Nullable
	private Spot point(Kind kind, float time, JsonObject row) {
		time = Math.min(time, end);
		// effects can share a time
		float at = kind == Kind.EFFECTS ? Clip.rounded(Math.max(0, time)) : free(time, time, SNAP, 0, end, times(kind, null));
		if (Float.isNaN(at)) return null;
		row.add("time", Clip.number(at, 4));
		return append(kind, "", "", row);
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

	void put(Spot spot, JsonElement entry) {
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
			float at = free(Mth.clamp(time, 0, end), row.from, fine ? FINE : SNAP, 0, end, times(Kind.EVENTS, row));
			if (Float.isNaN(at) || at == row.from) return spot;
			Spot moved = new Spot(Kind.EVENTS, Clip.number(at, 4).getAsString());
			edit(() -> put(moved, json.getAsJsonObject(Kind.EVENTS.key).remove(spot.at)));
			return moved;
		}
		if (spot.kind.point()) {
			float at = spot.kind == Kind.EFFECTS ? Clip.rounded(Mth.clamp(time, 0, end))
				: free(Mth.clamp(time, 0, end), row.from, fine ? FINE : SNAP, 0, end, times(spot.kind, row));
			if (!Float.isNaN(at) && at != row.from) set(spot, "time", Clip.number(at, 4));
			return spot;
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
			// recompute each drag step from the starting row, or rounding adds up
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
			// only a window that runs to the end can linger
			if (was.spot.kind == Kind.WINDOWS) row.remove("linger");
		}
		if (from == was.from && to == was.to || !(row.get("keyframes") instanceof JsonObject keys)) return;
		row.add("keyframes", scaled(keys, was, from, to));
	}

	// rounding must not put two keys on one time, or a movement's first key on its start
	private static JsonObject scaled(JsonObject keys, Row was, float from, float to) {
		float scale = was.to > was.from ? (to - from) / (was.to - was.from) : 1, step = 0.0001F;
		float before = was.spot.kind == Kind.MOVEMENT ? from : from - step;
		long left = was.keys.stream().filter(at -> at >= was.from && at <= was.to).count();
		JsonObject moved = new JsonObject();
		for (Map.Entry<String, JsonElement> key : RowKeys.sorted(keys).entrySet()) {
			String name = key.getKey();
			if (Animations.isNumber(name)) {
				float at = Float.parseFloat(name), now = from + (at - was.from) * scale;
				if (at >= was.from && at <= was.to) before = now = Clip.rounded(Mth.clamp(now, before + step, to - --left * step));
				name = Clip.number(now, 4).getAsString();
			}
			moved.add(name, key.getValue());
		}
		return moved;
	}

	@Nullable
	public JsonElement get(Spot spot, String key) {
		return spot.kind != Kind.EVENTS && entries(json, spot.kind).get(spot.at) instanceof JsonObject row ? row.get(key) : null;
	}

	public void set(Spot spot, String key, @Nullable JsonElement value) {
		JsonObject row = copy(spot);
		if (value == null) row.remove(key);
		else row.add(key, value);
		edit(() -> put(spot, row));
	}

	public JsonObject copy(Spot spot) {
		return entries(json, spot.kind).get(spot.at).getAsJsonObject().deepCopy();
	}

	private JsonObject preview() {
		if (preview == null) preview = PlayRows.preview(json, defaults());
		return preview;
	}

	public JsonObject preview(Spot spot) {
		return entries(preview(), spot.kind).get(spot.at).getAsJsonObject().deepCopy();
	}

	@Nullable
	public static JsonElement keep(@Nullable JsonElement was, @Nullable JsonElement now) {
		if (PlayRows.worksOut(was)) return now instanceof JsonArray ? now : was;
		if (!(was instanceof JsonArray old && now instanceof JsonArray list) || old.size() != list.size()) return now;
		JsonArray kept = new JsonArray();
		for (int i = 0; i < list.size(); i++) kept.add(PlayRows.worksOut(old.get(i)) ? old.get(i) : list.get(i));
		return kept;
	}

	@Nullable
	public static At at(String animation, String path) {
		String entry = "ucm." + animation;
		if (path.equals(entry)) return new At(null, "");
		if (!path.startsWith(entry + ".")) return null;
		String rest = path.substring(entry.length() + 1);
		for (Kind kind : Kind.values()) {
			if (!rest.startsWith(kind.key)) continue;
			Matcher row = (kind.named() ? NAMED : LISTED).matcher(rest.substring(kind.key.length()));
			if (!row.matches()) continue;
			String at = row.group(1) == null ? "0" : row.group(1), inside = row.group(2) == null ? "" : row.group(2);
			if (kind == Kind.EVENTS) inside = "actions" + inside;
			else if (kind == Kind.WINDOWS && !inside.isEmpty()) inside = inside.substring(1);
			return new At(new Spot(kind, at), inside);
		}
		return rest.matches("(values|events|windows)(\\..*)?") ? new At(null, rest) : null;
	}

	public boolean same(At at, JsonObject loaded) {
		if (at.spot != null) return Objects.equals(entries(json, at.spot.kind).get(at.spot.at), entries(loaded, at.spot.kind).get(at.spot.at));
		if (at.path.isEmpty()) return json.equals(loaded);
		if (at.path.startsWith("values.")) {
			String value = at.path.substring("values.".length());
			return Objects.equals(values().get(value), loaded.getAsJsonObject("values").get(value));
		}
		return Objects.equals(json.get(at.path), loaded.get(at.path));
	}

	@Nullable
	public Spot rename(Spot window, String name) {
		Map<String, JsonElement> windows = entries(json, Kind.WINDOWS);
		if (windows.containsKey(name) || !Parser.isName(name)) return null;
		JsonObject renamed = new JsonObject();
		windows.forEach((at, entry) -> renamed.add(at.equals(window.at) ? name : at, entry));
		edit(() -> json.add(Kind.WINDOWS.key, renamed));
		return new Spot(Kind.WINDOWS, name);
	}

	static List<String> uses(Move.Shape shape) {
		return switch (shape) {
			case ARC -> List.of("to", "range", "angle", "offset", "yaw", "height", "keyframes");
			case BOX -> List.of("to", "size", "offset", "yaw", "keyframes");
			case SPHERE -> List.of("to", "range", "offset", "yaw", "keyframes");
			case BLADE -> List.of("to", "range", "hand", "part");
			case THROWN -> List.of("range", "speed", "width", "pierce", "returns", "recall", "spin", "tilt");
		};
	}

	public boolean shape(Spot hitbox, Move.Shape shape) {
		Row row = row(hitbox);
		String name = shape.name().toLowerCase(Locale.ROOT);
		JsonObject changed = copy(hitbox);
		if (row.name.equals(name)) return false;
		if (changed.has("keyframes") && !(changed.get("keyframes") instanceof JsonObject keys && keys.asMap().values().stream().allMatch(JsonElement::isJsonObject))) return false;
		changed.addProperty("shape", name);
		// a swing's range is far too short for a throw
		if (shape == Move.Shape.THROWN || row.name.equals("thrown")) changed.remove("range");
		List<String> uses = uses(shape);
		for (Move.Shape other : Move.Shape.values()) uses(other).stream().filter(key -> !uses.contains(key)).forEach(changed::remove);
		if (changed.get("keyframes") instanceof JsonObject keys) {
			List<String> dropped = Stream.of("range", "angle", "size", "height").filter(field -> !uses.contains(field)).toList();
			keys.asMap().values().forEach(key -> dropped.forEach(key.getAsJsonObject()::remove));
		}
		JsonParser.parseString(switch (shape) {
			case ARC -> "{\"range\": 3, \"angle\": 90}";
			case BOX -> "{\"size\": [2, 2, 3]}";
			case SPHERE -> "{\"range\": 3}";
			case BLADE -> "{}";
			case THROWN -> "{\"range\": 8}";
		}).getAsJsonObject().asMap().forEach(changed.asMap()::putIfAbsent);
		if (shape != Move.Shape.THROWN && !changed.has("to")) {
			float from = start(row.from), to = Math.min(from + Kind.HITBOXES.length, end);
			if (Clip.rounded(to - from) < SNAP) return false;
			changed.add("from", Clip.number(from, 4));
			changed.add("to", Clip.number(to, 4));
		}
		edit(() -> put(hitbox, changed));
		return true;
	}

	public boolean push(Spot movement) {
		JsonObject row = copy(movement);
		if (row.has("impulse") || row.has("keyframes") && !row.get("keyframes").isJsonObject()) return false;
		row.remove("keyframes");
		row.add("impulse", vector(new Vec3(1, 0, 0)));
		edit(() -> put(movement, row));
		return true;
	}

	public boolean keyframes(Spot movement) {
		JsonObject row = copy(movement);
		if (!row.has("impulse") || row.has("keyframes")) return false;
		row.remove("impulse");
		Row at = row(movement);
		row.add("keyframes", ahead(within(at, at.to)));
		edit(() -> put(movement, row));
		return true;
	}

	public static JsonArray vector(Vec3 value) {
		JsonArray vector = new JsonArray();
		// an easing can swing past what loads
		for (double part : new double[]{value.x, value.y, value.z}) {
			vector.add(Clip.number((float) Mth.clamp(part, -MoveParser.MAX_RANGE, MoveParser.MAX_RANGE), 3));
		}
		return vector;
	}

	static float within(Row row, float time) {
		float at = Clip.rounded(Mth.clamp(time, row.from, row.to));
		if (at < row.from) return Clip.rounded(at + 0.0001F);
		return at > row.to ? Clip.rounded(at - 0.0001F) : at;
	}

	@Nullable
	public JsonElement actions(Spot spot) {
		return spot.kind == Kind.EVENTS ? entries(json, spot.kind).get(spot.at) : get(spot, "actions");
	}

	public void actions(Spot spot, JsonElement actions) {
		if (spot.kind == Kind.EVENTS) edit(() -> put(spot, actions));
		else set(spot, "actions", actions);
	}

	public Map<String, ValueType> variables(Spot spot) {
		Map<String, ValueType> variables = new LinkedHashMap<>();
		variables.put("this", ValueType.LIVING);
		variables.put("level", ValueType.LEVEL);
		if (spot.kind == Kind.HITBOXES) variables.put(target(spot), ValueType.LIVING);
		if (!json.has("values")) return variables;
		AnimationValues values = parsed(json.get("values"), Set.of(), new ArrayList<>());
		values.defaults().forEach((name, value) -> variables.put(name, AnimationValues.type(value)));
		values.broken().stream().filter(Parser::isName).forEach(name -> variables.putIfAbsent(name, ValueType.ANY));
		return variables;
	}

	private AnimationValues parsed(JsonElement values, Set<String> declared, List<LoadError> errors) {
		Set<String> taken = new HashSet<>(declared);
		taken.addAll(List.of("this", "level"));
		entries(json, Kind.HITBOXES).keySet().forEach(at -> taken.add(target(new Spot(Kind.HITBOXES, at))));
		return AnimationValues.parse(values, new Where(file(), "values"), taken, new Parser(file(), errors));
	}

	public Map<String, Float> defaults() {
		if (defaults == null) defaults = json.has("values") ? AnimationValues.numbers(parsed(json.get("values"), Set.of(), new ArrayList<>()).defaults()) : Map.of();
		return defaults;
	}

	public Map<String, JsonElement> values() {
		return json.get("values") instanceof JsonObject values ? values.asMap() : Map.of();
	}

	@Nullable
	public String value(String name, JsonPrimitive value) {
		JsonObject added = new JsonObject();
		added.add(name, value);
		// values that isn't an object would get thrown away
		boolean broken = json.has("values") && !json.get("values").isJsonObject();
		Set<String> declared = values().containsKey(name) ? Set.of() : declared(json);
		List<LoadError> errors = new ArrayList<>();
		parsed(broken ? json.get("values") : added, declared, errors);
		if (!errors.isEmpty()) return errors.getFirst().message();
		edit(() -> {
			if (!json.has("values")) json.add("values", new JsonObject());
			json.getAsJsonObject("values").add(name, value);
		});
		return null;
	}

	public void removeValue(String name) {
		edit(() -> {
			JsonObject values = json.getAsJsonObject("values");
			values.remove(name);
			if (values.isEmpty()) json.remove("values");
		});
	}

	public String target(Spot hitbox) {
		return get(hitbox, "target") instanceof JsonPrimitive p ? p.getAsString() : "target";
	}

	public boolean target(Spot hitbox, String name) {
		if (!Parser.isName(name) || name.equals("this") || name.equals("level") || values().containsKey(name)) return false;
		if (name.equals(target(hitbox))) return true;
		// rename from the pre-drag row, a half typed name could match another variable
		JsonObject row = entries(beforeDrag(), Kind.HITBOXES).get(hitbox.at).getAsJsonObject().deepCopy();
		String old = row.get("target") instanceof JsonPrimitive p ? p.getAsString() : "target";
		if (!name.equals(old) && declared(row).contains(name)) return false;
		if (name.equals("target")) row.remove("target");
		else row.addProperty("target", name);
		if (row.has("actions")) row.add("actions", renamed(row.get("actions"), old, name));
		edit(() -> put(hitbox, row));
		return true;
	}

	private static JsonElement renamed(JsonElement json, String from, String to) {
		if (json.equals(new JsonPrimitive("$" + from))) return new JsonPrimitive("$" + to);
		if (json instanceof JsonArray list) {
			for (int i = 0; i < list.size(); i++) {
				JsonElement item = list.get(i);
				list.set(i, renamed(item, from, to));
				// after this let, the name is its own variable
				if (redeclares(item, from)) break;
			}
		}
		if (json instanceof JsonObject object) {
			NodeType type = type(object);
			boolean own = names(object).contains(from);
			object.asMap().replaceAll((key, value) -> {
				// the then of do_then reads what do declared
				boolean shadowed = own && type.sees(key) || key.equals("then") && object.get("do") instanceof JsonArray body
					&& body.asList().stream().anyMatch(item -> redeclares(item, from));
				return isMeta(object, key) || shadowed ? value : renamed(value, from, to);
			});
		}
		return json;
	}

	private static boolean redeclares(JsonElement item, String name) {
		return item instanceof JsonObject block && isLet(type(block)) && names(block).contains(name);
	}

	private static Set<String> declared(JsonElement json) {
		Set<String> names = new HashSet<>();
		if (json instanceof JsonArray list) list.forEach(item -> names.addAll(declared(item)));
		if (json instanceof JsonObject object) {
			names.addAll(names(object));
			object.asMap().forEach((key, value) -> {
				if (!isMeta(object, key)) names.addAll(declared(value));
			});
		}
		return names;
	}

	// set_var's name refers to an existing one
	private static List<String> names(JsonObject block) {
		NodeType type = type(block);
		if (type == null || !isLet(type) && type.inputs().stream().noneMatch(input -> type.sees(input.name()))) return List.of();
		Stream<String> named = type.inputs().stream().filter(input -> input.kind() == NodeType.InputKind.NAME)
			.map(input -> block.get(input.name()) instanceof JsonPrimitive p ? p : input.fallback())
			.filter(Objects::nonNull).map(JsonPrimitive::getAsString);
		return Stream.concat(named, type.locals().keySet().stream()).toList();
	}

	@Nullable
	private static NodeType type(JsonObject block) {
		ResourceLocation id = Parser.id(text(block, "type"));
		return id == null ? null : ScriptRegistries.NODE_TYPES.get(id);
	}

	private static boolean isLet(@Nullable NodeType type) {
		return type != null && type == ScriptRegistries.NODE_TYPES.get(Constants.id("let"));
	}

	private static boolean isMeta(JsonObject object, String key) {
		return key.equals("meta") && object.has("type");
	}

	float snap(float time, boolean fine) {
		float step = fine ? FINE : SNAP, near = Math.round(time / step) * step;
		return Math.abs(end - time) < Math.abs(near - time) ? end : near;
	}

	private List<Float> times(Kind kind, @Nullable Row self) {
		return rows.stream().filter(row -> row != self && row.spot.kind == kind).map(Row::from).toList();
	}

	static float free(float time, float side, float step, float low, float high, List<Float> taken) {
		float way = side < time ? -step : step;
		for (int i = 0; i * step <= high - low; i++) {
			for (float each : new float[]{time + i * way, time - i * way}) {
				float at = Clip.rounded(each);
				if (at >= low && at <= high && taken.stream().noneMatch(other -> Math.abs(other - at) < Clip.SAME_TIME)) return at;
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
