package com.alexander.ucm.data;

import com.alexander.ucm.event.EntityFilter;
import com.alexander.ucm.event.EventIndex;
import com.alexander.ucm.event.ScriptEvent;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.Node;
import com.alexander.ucm.script.ScriptFunction;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.Compiler;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Overrides;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class Scripts {
	private static final String FUNCTIONS = "functions/";
	private static final String OVERRIDES = "overrides/";
	private static final String EVENTS = "events/";
	private static final Set<String> EVENT_KEYS = Set.of("trigger", "entities", "priority", "actions");

	private final Map<ResourceLocation, ScriptFunction> functions;
	private final Map<Trigger, EventIndex> events;
	private final List<LoadError> errors;

	private Scripts(Map<ResourceLocation, ScriptFunction> functions, Map<Trigger, EventIndex> events, List<LoadError> errors) {
		this.functions = functions;
		this.events = events;
		this.errors = errors;
	}

	public void install() {
		events.forEach(Trigger::use);
	}

	@Nullable
	public ScriptFunction function(ResourceLocation id) {
		return functions.get(id);
	}

	public EventIndex events(Trigger trigger) {
		return events.get(trigger);
	}

	public List<LoadError> errors() {
		return errors;
	}

	public static Scripts load(Map<ResourceLocation, JsonElement> files, Side side) {
		List<LoadError> errors = new ArrayList<>();
		Map<ResourceLocation, Source> sources = new TreeMap<>();
		Map<ResourceLocation, EventSource> eventSources = new TreeMap<>();
		Map<ResourceLocation, JsonElement> overrides = new TreeMap<>();
		Set<ResourceLocation> broken = new HashSet<>();
		files.forEach((file, json) -> {
			if (file.getPath().startsWith(FUNCTIONS)) {
				Source source = Source.parse(file, json, errors);
				if (source == null) broken.add(file);
				else sources.put(file, source);
			} else if (file.getPath().startsWith(EVENTS)) {
				EventSource source = EventSource.parse(file, json, errors);
				if (source == null) broken.add(file);
				else eventSources.put(file, source);
			} else if (file.getPath().startsWith(OVERRIDES)) {
				overrides.put(file, json);
			} else {
				errors.add(new LoadError(file, "", "not in a known folder, use ucm/functions/, ucm/events/ or ucm/overrides/"));
			}
		});

		Map<ResourceLocation, Map<String, Expr>> roots = new HashMap<>();
		sources.forEach((file, source) -> roots.put(file, source.roots()));
		eventSources.forEach((file, source) -> roots.put(file, source.roots()));
		Overrides.apply(overrides, roots, broken, errors);

		Map<ResourceLocation, ScriptFunction> functions = new HashMap<>();
		Map<ScriptFunction, Source> functionSources = new LinkedHashMap<>();
		sources.forEach((file, source) -> {
			ResourceLocation id = file.withPath(file.getPath().substring(FUNCTIONS.length()));
			ScriptFunction function = new ScriptFunction(id, source.params(), source.returns());
			functions.put(id, function);
			functionSources.put(function, source);
		});

		Map<ScriptFunction, Set<ScriptFunction>> calls = new LinkedHashMap<>();
		Set<ScriptFunction> failed = new HashSet<>();
		functionSources.forEach((function, source) -> {
			int firstError = errors.size();
			Compiler compiler = new Compiler(source.file(), side, functions, errors);
			int[] slots = new int[source.params().size()];
			int i = 0;
			for (Map.Entry<String, ValueType> param : source.params().entrySet()) {
				slots[i++] = compiler.declareLocal(param.getKey(), param.getValue());
			}
			Expr bodyExpr = source.roots().get("body");
			ActionNode body = bodyExpr == null ? c -> {} : compiler.actions(bodyExpr);
			Expr resultExpr = source.roots().containsKey("value") ? source.roots().get("value") : source.roots().get("result");
			Node result = resultExpr == null ? null : compiler.value(resultExpr, source.returns());
			if (compiler.failed()) {
				failed.add(function);
				blameOverrides(source.file(), errors, firstError);
			} else {
				function.define(slots, compiler.frameSize(), body, result);
			}
			calls.put(function, compiler.calls());
		});

		boolean changed = true;
		while (changed) {
			changed = false;
			for (Map.Entry<ScriptFunction, Set<ScriptFunction>> entry : calls.entrySet()) {
				ScriptFunction caller = entry.getKey();
				if (failed.contains(caller)) continue;
				ScriptFunction callee = brokenCallee(entry.getValue(), failed);
				if (callee == null) continue;
				errors.add(new LoadError(functionSources.get(caller).file(), "", "calls " + callee.id() + ", which failed to load"));
				failed.add(caller);
				changed = true;
			}
		}

		Map<Trigger, List<ScriptEvent>> byTrigger = new HashMap<>();
		eventSources.forEach((file, source) -> {
			int firstError = errors.size();
			Compiler compiler = new Compiler(file, side, functions, errors);
			int self = compiler.declareContext("this", source.trigger().self());
			int level = compiler.declareContext("level", ValueType.LEVEL);
			ActionNode body = compiler.actions(source.roots().get("actions"));
			if (compiler.failed()) {
				blameOverrides(file, errors, firstError);
				return;
			}
			ScriptFunction callee = brokenCallee(compiler.calls(), failed);
			if (callee != null) {
				errors.add(new LoadError(file, "", "calls " + callee.id() + ", which failed to load"));
				return;
			}
			byTrigger.computeIfAbsent(source.trigger(), t -> new ArrayList<>())
				.add(new ScriptEvent(file, source.priority(), source.filter(), body, compiler.frameSize(), self, level));
		});
		Map<Trigger, EventIndex> events = new HashMap<>();
		for (Trigger trigger : Triggers.REGISTRY) {
			events.put(trigger, new EventIndex(byTrigger.getOrDefault(trigger, List.of())));
		}

		failed.forEach(function -> functions.remove(function.id()));
		return new Scripts(Map.copyOf(functions), Map.copyOf(events), List.copyOf(errors));
	}

	private static void blameOverrides(ResourceLocation file, List<LoadError> errors, int from) {
		errors.subList(from, errors.size()).stream().map(LoadError::file).filter(f -> !f.equals(file)).distinct().toList()
			.forEach(override -> errors.add(new LoadError(file, "", "disabled because override " + override + " failed")));
	}

	@Nullable
	private static ScriptFunction brokenCallee(Set<ScriptFunction> calls, Set<ScriptFunction> failed) {
		for (ScriptFunction callee : calls) {
			if (failed.contains(callee)) return callee;
		}
		return null;
	}

	private record Source(ResourceLocation file, Map<String, ValueType> params, @Nullable ValueType returns, Map<String, Expr> roots) {
		@Nullable
		static Source parse(ResourceLocation file, JsonElement json, List<LoadError> errors) {
			Parser parser = new Parser(file, errors);
			if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");

			Map<String, ValueType> params = new LinkedHashMap<>();
			if (object.get("params") instanceof JsonObject declared) {
				declared.entrySet().forEach(entry -> {
					ValueType type = type(entry.getValue());
					if (!Parser.isName(entry.getKey())) parser.fail("params." + entry.getKey(), "expected a name like \"my_var\"");
					else if (type == null) parser.fail("params." + entry.getKey(), "unknown type " + entry.getValue());
					else params.put(entry.getKey(), type);
				});
			} else if (object.has("params")) {
				parser.fail("params", "expected an object like {\"amount\": \"number\"}");
			}

			ValueType returns = null;
			if (object.has("returns")) {
				returns = type(object.get("returns"));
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
			return parser.failed() ? null : new Source(file, params, returns, roots);
		}

		@Nullable
		private static ValueType type(JsonElement json) {
			return json instanceof JsonPrimitive p && p.isString() ? ValueType.parse(p.getAsString()) : null;
		}
	}

	private record EventSource(Trigger trigger, int priority, @Nullable EntityFilter filter, Map<String, Expr> roots) {
		@Nullable
		static EventSource parse(ResourceLocation file, JsonElement json, List<LoadError> errors) {
			Parser parser = new Parser(file, errors);
			if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");
			for (String key : object.keySet()) {
				if (!EVENT_KEYS.contains(key)) parser.fail(key, "unknown key '" + key + "'");
			}

			ResourceLocation triggerId = object.get("trigger") instanceof JsonPrimitive p && p.isString() ? Parser.id(p.getAsString()) : null;
			Trigger trigger = triggerId == null ? null : Triggers.REGISTRY.get(triggerId);
			if (trigger == null) parser.fail("trigger", object.has("trigger") ? "unknown trigger " + object.get("trigger") : "missing \"trigger\"");

			int priority = 0;
			if (object.get("priority") instanceof JsonPrimitive p && p.isNumber()) priority = p.getAsInt();
			else if (object.has("priority")) parser.fail("priority", "expected a number");

			EntityFilter filter = object.has("entities") ? filter(object.get("entities"), parser) : null;
			Map<String, Expr> roots = new LinkedHashMap<>();
			if (object.has("actions")) roots.put("actions", parser.expr(object.get("actions"), "actions"));
			else parser.fail("", "missing \"actions\"");
			return parser.failed() ? null : new EventSource(trigger, priority, filter, roots);
		}

		private static EntityFilter filter(JsonElement json, Parser parser) {
			Set<EntityType<?>> types = new HashSet<>();
			List<TagKey<EntityType<?>>> tags = new ArrayList<>();
			JsonArray list = json instanceof JsonArray array ? array : null;
			int count = list == null ? 1 : list.size();
			for (int i = 0; i < count; i++) {
				JsonElement entry = list == null ? json : list.get(i);
				String path = list == null ? "entities" : "entities[" + i + "]";
				String name = entry instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
				boolean tag = name.startsWith("#");
				ResourceLocation id = ResourceLocation.tryParse(tag ? name.substring(1) : name);
				if (id == null || id.getPath().isEmpty()) parser.fail(path, "expected an entity id or tag, like \"minecraft:zombie\" or \"#minecraft:undead\"");
				else if (tag) tags.add(TagKey.create(Registries.ENTITY_TYPE, id));
				else if (BuiltInRegistries.ENTITY_TYPE.containsKey(id)) types.add(BuiltInRegistries.ENTITY_TYPE.get(id));
				else parser.fail(path, "unknown entity '" + id + "'");
			}
			return new EntityFilter(Set.copyOf(types), List.copyOf(tags));
		}
	}
}
