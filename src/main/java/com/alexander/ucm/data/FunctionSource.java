package com.alexander.ucm.data;

import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

record FunctionSource(ResourceLocation file, Map<String, ValueType> params, @Nullable ValueType returns, Map<String, Expr> roots) {
	@Nullable
	static FunctionSource parse(ResourceLocation file, JsonElement json, Map<ResourceLocation, ValueType> types, Parser parser) {
		if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");

		Map<String, ValueType> params = new LinkedHashMap<>();
		if (object.get("params") instanceof JsonObject declared) {
			declared.entrySet().forEach(entry -> {
				ValueType type = type(entry.getValue(), types, parser);
				if (!Parser.isName(entry.getKey())) parser.fail("params." + entry.getKey(), "expected a name like \"my_var\"");
				else if (type == null) parser.fail("params." + entry.getKey(), "unknown type " + entry.getValue());
				else params.put(entry.getKey(), type);
			});
		} else if (object.has("params")) {
			parser.fail("params", "expected an object like {\"amount\": \"number\"}");
		}

		ValueType returns = null;
		if (object.has("returns")) {
			returns = type(object.get("returns"), types, parser);
			if (returns == null) parser.fail("returns", "unknown type " + object.get("returns"));
		}

		Map<String, Expr> roots = new LinkedHashMap<>();
		for (String key : List.of("body", "result", "value")) {
			if (object.has(key)) roots.put(key, parser.expr(object.get(key), key));
		}
		boolean gives = roots.containsKey("result") || roots.containsKey("value");
		if (roots.containsKey("value") && roots.size() > 1) parser.fail("value", "use either \"value\" or \"body\" with \"result\"");
		if (object.has("returns") && !gives) parser.fail("", "returns " + returns + " but has no \"result\"");
		if (!object.has("returns") && gives) parser.fail("", "has a result but no \"returns\" type");
		return parser.failed() ? null : new FunctionSource(file, params, returns, roots);
	}

	@Nullable
	static ValueType type(JsonElement json, Map<ResourceLocation, ValueType> types, Parser parser) {
		return json instanceof JsonPrimitive p && p.isString() ? ValueType.parse(p.getAsString(), parser.namespace(), types) : null;
	}
}
