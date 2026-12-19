package com.alexander.ucm.editor.anim;

import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import java.util.stream.IntStream;

public final class Attack extends Draft {
	private Move move;

	public Attack(ResourceLocation file, JsonObject json) {
		super(file, json);
		compile();
	}

	public Move move() {
		return move;
	}

	public List<Integer> hits() {
		return IntStream.range(0, move.phases().size()).filter(i -> move.phases().get(i).hit() != null).boxed().toList();
	}

	public Move.Hit hit(int phase) {
		return move.phases().get(phase).hit();
	}

	public void set(int phase, String field, float value) {
		edit(() -> json(phase).add(field, Clip.number(value, 3)));
	}

	public void set(int phase, float at, String field, float value) {
		edit(() -> area(phase, at).add(field, Clip.number(value, 3)));
	}

	public void set(int phase, float at, String field, Vec3 value) {
		edit(() -> area(phase, at).add(field, vector(value)));
	}

	public void resize(Move from, int phase, int wanted, double attackSpeed) {
		int[] ticks = from.durations(attackSpeed);
		boolean last = phase == ticks.length - 1;
		if (last && from.length() != 0) return;
		int length = Mth.clamp(wanted, 1, last ? Moves.MAX_TICKS : ticks[phase] + ticks[phase + 1] - 1), by = length - ticks[phase];
		ticks[phase] = length;
		if (!last) ticks[phase + 1] -= by;
		float[] durations = new float[ticks.length];
		for (int i = 0; i < ticks.length; i++) durations[i] = by == 0 || from.length() != 0 ? from.phases().get(i).duration() : ticks[i];
		if (by != 0 && from.length() != 0) {
			double total = from.scaledLength(attackSpeed);
			moveBorder(durations, phase, Arrays.stream(ticks, 0, phase + 1).sum() / total);
			if (!fits(durations, ticks, total)) {
				for (int i = 0; i < ticks.length; i++) durations[i] = ticks[i];
				if (!fits(durations, ticks, total)) return;
			}
		}
		edit(() -> {
			for (int i = 0; i < durations.length; i++) json.getAsJsonArray("phases").get(i).getAsJsonObject().add("duration", Clip.number(durations[i], 6));
		});
	}

	private static void moveBorder(float[] weights, int phase, double part) {
		double all = 0, before = 0;
		for (int i = 0; i < weights.length; i++) {
			all += weights[i];
			if (i < phase) before += weights[i];
		}
		float both = weights[phase] + weights[phase + 1];
		weights[phase] = Math.round((part * all - before) * 1000) / 1000F;
		weights[phase + 1] = both - weights[phase];
	}

	private static boolean fits(float[] weights, int[] ticks, double total) {
		for (float weight : weights) {
			if (weight < 0.001F) return false;
		}
		return Arrays.equals(Move.scaled(weights, total), ticks);
	}

	public List<Float> times(int phase) {
		return hit(phase).keys().stream().map(Move.Key::at).toList();
	}

	public float keyAt(int phase, float at) {
		return times(phase).stream().filter(key -> Math.abs(key - at) < 0.0005F).findFirst().orElse(Float.NaN);
	}

	public void addKey(int phase, float at) {
		if (!Float.isNaN(keyAt(phase, at))) return;
		edit(() -> {
			TreeMap<Float, JsonElement> keys = keys(phase);
			keys.put(at, full(hit(phase).at(at)));
			write(phase, keys);
		});
	}

	public void deleteKey(int phase, float at) {
		float key = keyAt(phase, at);
		if (Float.isNaN(key)) return;
		edit(() -> {
			TreeMap<Float, JsonElement> keys = keys(phase);
			JsonElement removed = keys.remove(key);
			write(phase, keys);
			if (keys.isEmpty()) removed.getAsJsonObject().entrySet().forEach(field -> json(phase).add(field.getKey(), field.getValue()));
		});
	}

	public boolean moveKey(int phase, float from, float to) {
		float key = keyAt(phase, from), other = keyAt(phase, to);
		if (Float.isNaN(key) || !Float.isNaN(other) && other != key) return false;
		edit(() -> {
			TreeMap<Float, JsonElement> keys = keys(phase);
			keys.put(to, keys.remove(key));
			write(phase, keys);
		});
		return true;
	}

	public void shape(int phase, Move.Shape shape) {
		if (shape == hit(phase).area().shape()) return;
		edit(() -> {
			JsonObject hit = json(phase);
			hit.addProperty("shape", shape.name().toLowerCase(Locale.ROOT));
			reshape(hit, shape);
			keys(phase).values().forEach(key -> reshape(key.getAsJsonObject(), shape));
		});
	}

	private static void reshape(JsonObject area, Move.Shape shape) {
		if (shape != Move.Shape.ARC) area.remove("angle");
		if (shape == Move.Shape.BOX && area.has("range")) area.add("size", vector(new Vec3(2, 2, reach(area.remove("range").getAsFloat()))));
		else if (shape != Move.Shape.BOX && area.has("size")) area.add("range", Clip.number(reach(area.remove("size").getAsJsonArray().get(2).getAsFloat()), 3));
	}

	private JsonObject area(int phase, float at) {
		TreeMap<Float, JsonElement> keys = keys(phase);
		if (keys.isEmpty()) return json(phase);
		float key = keyAt(phase, at);
		if (!Float.isNaN(key)) return keys.get(key).getAsJsonObject();
		JsonObject added = full(hit(phase).at(at));
		keys.put(at, added);
		write(phase, keys);
		return added;
	}

	private static JsonObject full(Move.Area area) {
		JsonObject json = new JsonObject();
		if (area.shape() == Move.Shape.BOX) json.add("size", vector(area.size()));
		else json.add("range", Clip.number(reach(area.range()), 3));
		if (area.shape() == Move.Shape.ARC) json.add("angle", Clip.number(area.angle(), 3));
		json.add("offset", vector(area.offset()));
		json.add("yaw", Clip.number(area.yaw(), 3));
		return json;
	}

	private static JsonArray vector(Vec3 value) {
		JsonArray vector = new JsonArray();
		for (double part : new double[] {value.x, value.y, value.z}) vector.add(Clip.number((float) part, 3));
		return vector;
	}

	private TreeMap<Float, JsonElement> keys(int phase) {
		TreeMap<Float, JsonElement> keys = new TreeMap<>();
		if (json(phase).get("keys") instanceof JsonObject list) list.entrySet().forEach(key -> keys.put(Float.parseFloat(key.getKey()), key.getValue()));
		return keys;
	}

	private void write(int phase, TreeMap<Float, JsonElement> keys) {
		if (keys.isEmpty()) {
			json(phase).remove("keys");
			return;
		}
		JsonObject list = new JsonObject();
		keys.forEach((at, key) -> list.add(Clip.number(at, 4).getAsString(), key));
		json(phase).add("keys", list);
	}

	private JsonObject json(int phase) {
		return json.getAsJsonArray("phases").get(phase).getAsJsonObject().getAsJsonObject("hit");
	}

	private static float reach(float value) {
		return Math.max(value, 0.001F);
	}

	@Override
	protected void compile() {
		move = Moves.parse(file(), json);
		if (move == null) throw new IllegalStateException(file() + " doesn't load");
	}
}
