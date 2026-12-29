package com.alexander.ucm.script.compile;

import com.alexander.ucm.Constants;
import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.NodeSpec;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.Where;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public final class Parser {
	private static final Map<String, String> RENAMED = Map.of("start", "after", "end", "before", "keys", "keyframes",
		"interruptible", "replaceable", "interrupt", "replace");
	private static final Pattern NAME = Pattern.compile("[a-z_][a-z0-9_]*");

	private final ResourceLocation file;
	private final List<LoadError> errors;
	private final Map<JsonElement, Where> moved;
	private final Map<String, ResourceLocation> overridden;
	private final Map<String, Where> ids = new HashMap<>();
	private boolean failed;

	public Parser(ResourceLocation file, List<LoadError> errors) {
		this(file, errors, new IdentityHashMap<>(), Map.of());
	}

	Parser(ResourceLocation file, List<LoadError> errors, Map<JsonElement, Where> moved, Map<String, ResourceLocation> overridden) {
		this.file = file;
		this.errors = errors;
		this.moved = moved;
		this.overridden = overridden;
	}

	@Nullable
	public static ResourceLocation id(String id) {
		return id(id, Constants.MOD_ID);
	}

	@Nullable
	public static ResourceLocation id(String id, String namespace) {
		return id.indexOf(':') < 0 ? ResourceLocation.tryBuild(namespace, id) : ResourceLocation.tryParse(id);
	}

	@Nullable
	public ResourceLocation id(@Nullable JsonElement json, String at, String namespace) {
		ResourceLocation id = json instanceof JsonPrimitive p && p.isString() ? id(p.getAsString(), namespace) : null;
		return id == null || id.getPath().isEmpty() ? fail(at, "expected a name like \"" + namespace + ":flame\"") : id;
	}

	public static String shortId(ResourceLocation id) {
		return id.getNamespace().equals(Constants.MOD_ID) ? id.getPath() : id.toString();
	}

	public static boolean whole(JsonPrimitive p) {
		if (!p.isNumber()) return false;
		double value = p.getAsDouble();
		return value == Math.rint(value) && value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE;
	}

	public static boolean isName(String name) {
		return NAME.matcher(name).matches();
	}

	public String namespace() {
		return file.getNamespace();
	}

	public boolean failed() {
		return failed;
	}

	@Nullable
	public <T> T fail(String path, String message) {
		fail(new Where(file, path), message);
		Where written = written(path);
		return written.file().equals(file) ? null : fail(written, message);
	}

	private Where written(String path) {
		return overridden.keySet().stream().filter(set -> inside(path, set)).max(Comparator.comparingInt(String::length))
			.map(set -> new Where(overridden.get(set), "replace" + path.substring(set.length()))).orElse(new Where(file, path));
	}

	static boolean inside(String path, String around) {
		return path.equals(around) || path.startsWith(around + ".") || path.startsWith(around + "[");
	}

	@Nullable
	public <T> T fail(Where where, String message) {
		errors.add(new LoadError(where, message));
		failed = true;
		return null;
	}

	@Nullable
	public Expr parse(JsonElement json, Where where, NodeType.InputKind kind) {
		return switch (kind) {
			case VALUE -> json instanceof JsonObject object && !object.has("type") ? arguments(object, where) : expr(json, where);
			case ACTIONS -> expr(json, where);
			case NAME -> json instanceof JsonPrimitive p && p.isString() && isName(p.getAsString())
				? new Expr.Literal(p, where) : fail(where, "expected a variable name like \"my_var\"");
			case ID -> json instanceof JsonPrimitive p && p.isString() && id(p.getAsString()) != null
				? new Expr.Literal(p, where) : fail(where, "expected an id like \"namespace:path\"");
			case ARGS -> json instanceof JsonObject object && !object.has("type") ? arguments(object, where) : fail(where, "expected an object of arguments");
		};
	}

	@Nullable
	public Expr expr(JsonElement json, String root) {
		return expr(json, written(root));
	}

	@Nullable
	public Expr expr(JsonElement json, Where slot) {
		Where where = moved.getOrDefault(json, slot);
		if (json instanceof JsonObject object) return node(object, where);
		if (json instanceof JsonArray array) {
			List<Expr> items = new ArrayList<>(array.size());
			for (int i = 0; i < array.size(); i++) {
				items.add(expr(array.get(i), where.index(i)));
			}
			return new Expr.ListOf(items, where);
		}
		if (!(json instanceof JsonPrimitive p)) return fail(where, "expected a value, got null");
		if (!p.isString() || !p.getAsString().startsWith("$")) return new Expr.Literal(p, where);

		String text = p.getAsString();
		if (text.startsWith("$$")) return new Expr.Literal(new JsonPrimitive(text.substring(1)), where);
		String name = text.substring(1);
		return isName(name) ? new Expr.Var(name, where) : fail(where, "bad variable name '" + text + "'");
	}

	@Nullable
	private NodeSpec node(JsonObject object, Where where) {
		if (!(object.get("type") instanceof JsonPrimitive typeName) || !typeName.isString()) return fail(where, "missing \"type\"");
		ResourceLocation typeId = id(typeName.getAsString());
		NodeType type = typeId == null ? null : ScriptRegistries.NODE_TYPES.get(typeId);
		if (type == null) return fail(moved.getOrDefault(typeName, where.child("type")), "unknown node type '" + typeName.getAsString() + "'");

		String id = null;
		JsonObject meta = null;
		Map<String, Expr> args = new LinkedHashMap<>();
		for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
			String key = entry.getKey();
			Where at = moved.getOrDefault(entry.getValue(), where.child(key));
			switch (key) {
				case "type" -> {
				}
				case "id" -> id = nodeId(entry.getValue(), at);
				case "meta" -> meta = entry.getValue() instanceof JsonObject m ? m : fail(at, "meta must be an object");
				default -> {
					NodeType.Input input = type.input(key);
					if (input == null) fail(at, "unknown input '" + key + "' on " + shortId(typeId) +
						renamed(key, type.inputs().stream().map(NodeType.Input::name).toList()));
					else args.put(key, parse(entry.getValue(), at, input.kind()));
				}
			}
		}
		for (NodeType.Input input : type.inputs()) {
			if (input.required() && !args.containsKey(input.name())) fail(where.child(input.name()), "missing, it needs " + needs(input));
		}
		return new NodeSpec(typeId, args, id, meta, where);
	}

	private static String needs(NodeType.Input input) {
		return switch (input.kind()) {
			case VALUE -> input.type().words();
			case ACTIONS -> "a list of actions";
			case NAME -> "a name";
			case ID -> "an id";
			case ARGS -> "arguments";
		};
	}

	@Nullable
	private String nodeId(JsonElement json, Where where) {
		if (!(json instanceof JsonPrimitive p) || !p.isString()) return fail(where, "id must be a string");
		// $original used twice repeats a block, that's not a duplicate
		Where first = ids.putIfAbsent(p.getAsString(), where);
		return first == null || first.equals(where) ? p.getAsString() : fail(where, "duplicate id '" + p.getAsString() + "'");
	}

	private Expr.MapOf arguments(JsonObject object, Where where) {
		Map<String, Expr> entries = new LinkedHashMap<>();
		object.entrySet().forEach(entry -> entries.put(entry.getKey(), expr(entry.getValue(), where.child(entry.getKey()))));
		return new Expr.MapOf(entries, where);
	}

	public static String renamed(String key, Collection<String> known) {
		String current = RENAMED.get(key);
		return current != null && known.contains(current) ? ", it's '" + current + "' now" : "";
	}
}
