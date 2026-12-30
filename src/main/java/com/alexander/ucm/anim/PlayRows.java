package com.alexander.ucm.anim;

import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.Node;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Compiler;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public record PlayRows(List<Double> results, List<HitboxRow> hitboxes, List<AnimationMovement> movements, List<AnimationCamera> cameras,
	List<AnimationEffect> effects) {
	private static final Set<String> KINDS = Set.of("hitboxes", "movement", "camera", "effects");
	private static final Set<String> FLAGS = Set.of("allies", "through_walls", "returns", "recall", "reset", "turn");
	// the editor timeline draws the times
	private static final Set<String> FIXED = Set.of("from", "to", "time", "actions", "target", "effect");
	private static final int MAX_NESTING = 16;
	private static int nesting;
	public static final String FIXED_TIME = "times stay numbers, a value or a block can't go here";

	private record Field(String path, JsonElement json, boolean flag, Consumer<JsonElement> put) {
		private void fill(double result) {
			put.accept(flag ? new JsonPrimitive(result != 0) : new JsonPrimitive(result));
		}

		// every parser accepts it, a part has to start below its end
		private double standIn() {
			return flag || path.endsWith(".part[0]") ? 0 : 1;
		}

		private double fallback() {
			String key = path.substring(path.lastIndexOf('.') + 1);
			return switch (key) {
				case "returns", "turn", "part[1]", "input" -> 1;
				case "range" -> 3;
				case "angle" -> 90;
				case "size[0]", "size[1]", "size[2]" -> 2;
				case "speed" -> 1.2;
				case "width" -> 0.8;
				case "spin" -> 40;
				default -> 0;
			};
		}
	}

	private static List<Field> fields(JsonObject entry, String at) {
		List<Field> fields = new ArrayList<>();
		entry.entrySet().forEach(kind -> {
			if (!KINDS.contains(kind.getKey())) return;
			String path = at + "." + kind.getKey();
			if (kind.getValue() instanceof JsonArray rows) {
				for (int i = 0; i < rows.size(); i++) row(rows.get(i), path + "[" + i + "]", fields);
			} else {
				row(kind.getValue(), path, fields);
			}
		});
		return fields;
	}

	private static void row(JsonElement json, String at, List<Field> fields) {
		if (!(json instanceof JsonObject row)) return;
		row.entrySet().forEach(entry -> {
			String key = entry.getKey();
			if (!FIXED.contains(key)) find(entry.getValue(), at + "." + key, FLAGS.contains(key), value -> row.add(key, value), fields);
		});
	}

	private static void find(JsonElement json, String path, boolean flag, Consumer<JsonElement> put, List<Field> fields) {
		if (worksOut(json)) {
			fields.add(new Field(path, json, flag, put));
		} else if (json instanceof JsonArray list) {
			for (int i = 0; i < list.size(); i++) {
				int index = i;
				find(list.get(i), path + "[" + i + "]", flag, value -> list.set(index, value), fields);
			}
		} else if (json instanceof JsonObject object) {
			object.entrySet().forEach(entry -> find(entry.getValue(), path + "." + entry.getKey(), flag,
				value -> object.add(entry.getKey(), value), fields));
		}
	}

	public static boolean worksOut(@Nullable JsonElement json) {
		return json instanceof JsonPrimitive p && p.isString() && p.getAsString().startsWith("$") || isBlock(json);
	}

	public static boolean isBlock(@Nullable JsonElement json) {
		return json instanceof JsonObject block && block.has("type");
	}

	public static JsonObject preview(JsonObject entry, Map<String, Float> defaults) {
		JsonObject copy = entry.deepCopy();
		for (Field field : fields(copy, "")) {
			Float value = field.json instanceof JsonPrimitive name ? defaults.get(name.getAsString().substring(1)) : null;
			field.fill(value == null ? field.fallback() : value);
		}
		return copy;
	}

	// one broken key would drop the whole camera list
	static JsonArray ready(JsonElement rows) {
		JsonArray ready = new JsonArray();
		for (JsonElement row : HitboxRow.list(rows)) {
			List<Field> fields = new ArrayList<>();
			row(row, "", fields);
			if (fields.isEmpty()) ready.add(row);
		}
		return ready;
	}

	static void hide(JsonObject entry) {
		fields(entry, "").forEach(field -> field.put.accept(new JsonPrimitive("$")));
	}

	public record Source(Animation animation, JsonObject entry, Where where) {
		@Nullable
		static Source of(Animation animation, JsonObject entry, Where where) {
			return fields(entry, where.path()).isEmpty() ? null : new Source(animation, entry, where);
		}

		JsonObject standIns() {
			JsonObject copy = entry.deepCopy();
			fields(copy, where.path()).forEach(field -> field.fill(field.standIn()));
			return copy;
		}

		public List<Node> compile(Compiler compiler, List<LoadError> errors) {
			Parser parser = new Parser(where.file(), errors);
			List<Node> nodes = new ArrayList<>();
			for (Field field : fields(entry, where.path())) {
				Expr expr = parser.expr(field.json, field.path);
				if (expr != null) nodes.add(compiler.value(expr, field.flag ? ValueType.BOOLEAN : ValueType.NUMBER));
			}
			return parser.failed() || compiler.failed() ? List.of() : nodes;
		}

		public int count() {
			return fields(entry, where.path()).size();
		}

		public List<HitboxRow> guessHitboxes() {
			List<LoadError> errors = new ArrayList<>();
			return read(preview(entry, Map.of()), "hitboxes", HitboxRow::parseAll, new Parser(where.file(), errors), errors);
		}

		public PlayRows rows(List<Double> results, List<LoadError> errors) {
			JsonObject copy = entry.deepCopy();
			List<Field> fields = fields(copy, where.path());
			for (int i = 0; i < fields.size(); i++) fields.get(i).fill(results.get(i));
			Parser parser = new Parser(where.file(), errors);
			return new PlayRows(results, read(copy, "hitboxes", HitboxRow::parseAll, parser, errors), read(copy, "movement", AnimationMovement::parse, parser, errors),
				read(copy, "camera", AnimationCamera::parse, parser, errors), read(copy, "effects",
				(animation, json, at, p, list) -> AnimationEffect.parse(animation, json, at, p, list, (row, where) -> {}), parser, errors));
		}

		private <T> List<T> read(JsonObject entry, String key, AnimationRows.Rows<T> rows, Parser parser, List<LoadError> errors) {
			return entry.has(key) ? rows.parse(animation, entry.get(key), where.child(key), parser, errors) : List.of();
		}
	}

	public record Script(Source source, List<Node> fields, int frameSize, int self, int level, Map<String, Integer> values) {
		public PlayRows play(LivingEntity entity, Level level, Map<String, Object> values, int budget) {
			if (fields.isEmpty()) throw new ScriptException("can't play, a field of its rows didn't load", source.where);
			// a block can call a function that plays this animation again
			if (nesting >= MAX_NESTING) throw new ScriptException("too many animations start each other through their fields", source.where);
			Ctx c = new Ctx(frameSize, budget);
			c.obj(self, entity);
			c.obj(this.level, level);
			AnimationValues.put(c, this.values, values);
			List<Double> results = new ArrayList<>();
			nesting++;
			try {
				for (Node field : fields) results.add(field instanceof BoolNode flag ? flag.eval(c) ? 1.0 : 0.0 : ((NumberNode) field).eval(c));
			} finally {
				nesting--;
			}
			List<LoadError> errors = new ArrayList<>();
			PlayRows rows = source.rows(List.copyOf(results), errors);
			if (errors.isEmpty()) return rows;
			LoadError error = errors.getFirst();
			throw new ScriptException(error.message(), new Where(error.file(), error.path()));
		}
	}

	public static Map<ResourceLocation, Source> load(Map<ResourceLocation, JsonElement> files, Map<Where, Animation> spots) {
		Map<ResourceLocation, Source> sources = new HashMap<>();
		AnimationRows.entries(files, spots, (animation, entry, where) -> {
			Source source = Source.of(animation, entry, where);
			if (source != null) sources.put(animation.id(), source);
		});
		return sources;
	}

	@Nullable
	HitboxRow hitbox(int index) {
		for (HitboxRow row : hitboxes) {
			if (row.index() == index) return row;
		}
		return null;
	}
}
