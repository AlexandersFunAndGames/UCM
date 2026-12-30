package com.alexander.ucm.anim;

import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Compiler;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public record AnimationValues(Map<String, Object> defaults, Set<String> broken) {
	public static final AnimationValues NONE = new AnimationValues(Map.of(), Set.of());

	public static AnimationValues parse(JsonElement json, Where at, Set<String> taken, Parser parser) {
		if (!(json instanceof JsonObject object)) {
			parser.fail(at, "expected an object like {\"damage\": 1.2}");
			return NONE;
		}
		Map<String, Object> defaults = new LinkedHashMap<>();
		Set<String> broken = new HashSet<>();
		object.entrySet().forEach(entry -> {
			String name = entry.getKey();
			Where where = at.child(name);
			if (!Parser.isName(name)) parser.fail(where, "'" + name + "' can't be a name, use one like \"damage\"");
			else if (taken.contains(name)) parser.fail(where, "$" + name + " is already something else here");
			else if (name.equals("type")) parser.fail(where, "a value can't be named type, blocks already use that name");
			else if (entry.getValue() instanceof JsonPrimitive p && parser.expr(p, where) instanceof Expr.Literal literal)
				defaults.put(name, plain(literal.value()));
			else parser.fail(where, "expected a number, a text or true or false");
			if (!defaults.containsKey(name)) broken.add(name);
		});
		return new AnimationValues(defaults, broken);
	}

	public static Map<ResourceLocation, Map<String, Float>> load(Map<ResourceLocation, JsonElement> files, Map<Where, Animation> spots) {
		Map<ResourceLocation, Map<String, Float>> values = new HashMap<>();
		AnimationRows.entries(files, spots, (animation, entry, where) -> {
			if (entry.has("values")) values.put(animation.id(),
				numbers(parse(entry.get("values"), where.child("values"), Set.of(), new Parser(where.file(), new ArrayList<>())).defaults));
		});
		return values;
	}

	// null when it can be passed, value is null while it isn't known yet
	@Nullable
	public static String wrong(ResourceLocation id, Map<String, Object> defaults, String name, @Nullable Float value) {
		if (!defaults.containsKey(name)) return id + " has no value '" + name + "'";
		return value == null || Float.isFinite(value) ? null : "'" + name + "' of " + id + " can't be " + value;
	}

	public static Map<String, Float> numbers(Map<String, Object> values) {
		Map<String, Float> numbers = new LinkedHashMap<>();
		values.forEach((name, value) -> {
			if (value instanceof Number number) numbers.put(name, number.floatValue());
			else if (value instanceof Boolean flag) numbers.put(name, flag ? 1F : 0F);
		});
		return numbers;
	}

	private static Object plain(JsonPrimitive p) {
		if (p.isNumber()) return p.getAsDouble();
		return p.isBoolean() ? (Object) p.getAsBoolean() : p.getAsString();
	}

	public static ValueType type(@Nullable Object value) {
		if (value instanceof Number) return ValueType.NUMBER;
		if (value instanceof Boolean) return ValueType.BOOLEAN;
		return value instanceof String ? ValueType.STRING : ValueType.ANY;
	}

	public Map<String, Integer> declare(Compiler compiler) {
		broken.forEach(compiler::broken);
		Map<String, Integer> slots = new HashMap<>();
		defaults.forEach((name, value) -> slots.put(name, compiler.declareContext(name, type(value))));
		return slots;
	}

	Map<String, Object> with(Map<String, Object> given) {
		Map<String, Object> values = new HashMap<>(defaults);
		values.replaceAll((name, fallback) -> type(given.get(name)) == type(fallback) ? given.get(name) : fallback);
		return values;
	}

	static void put(Ctx c, Map<String, Integer> slots, Map<String, Object> values) {
		slots.forEach((name, slot) -> c.set(slot, type(values.get(name)), values.get(name)));
	}
}
