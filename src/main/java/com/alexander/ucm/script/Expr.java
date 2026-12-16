package com.alexander.ucm.script;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

public sealed interface Expr permits NodeSpec, Expr.Literal, Expr.Var, Expr.ListOf, Expr.MapOf {
	Where where();

	JsonElement encode();

	Expr map(UnaryOperator<Expr> f);

	record Literal(JsonPrimitive value, Where where) implements Expr {
		@Override
		public JsonElement encode() {
			return value.isString() && value.getAsString().startsWith("$") ? new JsonPrimitive("$" + value.getAsString()) : value;
		}

		@Override
		public Expr map(UnaryOperator<Expr> f) {
			return f.apply(this);
		}
	}

	record Var(String name, Where where) implements Expr {
		@Override
		public JsonElement encode() {
			return new JsonPrimitive("$" + name);
		}

		@Override
		public Expr map(UnaryOperator<Expr> f) {
			return f.apply(this);
		}
	}

	record ListOf(List<Expr> items, Where where) implements Expr {
		@Override
		public JsonElement encode() {
			JsonArray array = new JsonArray();
			items.forEach(item -> array.add(item.encode()));
			return array;
		}

		@Override
		public Expr map(UnaryOperator<Expr> f) {
			List<Expr> mapped = new ArrayList<>(items.size());
			boolean changed = false;
			for (Expr item : items) {
				Expr m = item.map(f);
				changed |= m != item;
				mapped.add(m);
			}
			return f.apply(changed ? new ListOf(mapped, where) : this);
		}
	}

	record MapOf(Map<String, Expr> entries, Where where) implements Expr {
		@Override
		public JsonElement encode() {
			JsonObject object = new JsonObject();
			entries.forEach((key, value) -> object.add(key, value.encode()));
			return object;
		}

		@Override
		public Expr map(UnaryOperator<Expr> f) {
			Map<String, Expr> mapped = mapAll(entries, f);
			return f.apply(mapped == entries ? this : new MapOf(mapped, where));
		}
	}

	static Map<String, Expr> mapAll(Map<String, Expr> entries, UnaryOperator<Expr> f) {
		Map<String, Expr> mapped = new LinkedHashMap<>();
		boolean changed = false;
		for (Map.Entry<String, Expr> entry : entries.entrySet()) {
			Expr m = entry.getValue().map(f);
			changed |= m != entry.getValue();
			mapped.put(entry.getKey(), m);
		}
		return changed ? mapped : entries;
	}
}
