package com.alexander.ucm.script.compile;

import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.input.PackKey;
import com.alexander.ucm.particle.ParticleFile;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.Node;
import com.alexander.ucm.script.NodeSpec;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ScriptFunction;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.store.DataKey;
import com.alexander.ucm.store.Table;
import com.google.gson.JsonPrimitive;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.apache.commons.lang3.StringUtils;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public final class Compiler {
	private final ResourceLocation file;
	private final Side side;
	@Nullable
	private final HolderLookup.Provider registries;
	private final Map<ResourceLocation, ScriptFunction> functions;
	private final Map<ResourceLocation, ValueType> types;
	private final Map<ResourceLocation, DataKey> keys;
	private final Map<ResourceLocation, Table> tables;
	private final Set<ResourceLocation> packKeys;
	private final Map<ResourceLocation, ParticleFile> particles;
	private final Set<ResourceLocation> particleFiles;
	private final Map<ResourceLocation, EffectFile> effects;
	private final Set<ResourceLocation> effectFiles;
	// null on clients, they only hear of the ones that loaded
	@Nullable
	private final Set<ResourceLocation> stateFiles;
	private final Set<ResourceLocation> savedDamageTypes;
	private final List<LoadError> errors;
	private final Set<ScriptFunction> calls = new HashSet<>();
	private final ArrayDeque<Map<String, Var>> scopes = new ArrayDeque<>();
	private final ArrayDeque<Integer> scopeStarts = new ArrayDeque<>();
	private final Set<String> broken = new HashSet<>();
	private int next;
	private int frameSize;
	private boolean failed;
	private boolean cancellable;

	public Compiler(ResourceLocation file, Side side, @Nullable HolderLookup.Provider registries,
		Map<ResourceLocation, ScriptFunction> functions, Map<ResourceLocation, ValueType> types, Map<ResourceLocation, DataKey> keys,
		Map<ResourceLocation, Table> tables, Set<ResourceLocation> packKeys, Map<ResourceLocation, ParticleFile> particles,
		Set<ResourceLocation> particleFiles, Map<ResourceLocation, EffectFile> effects, Set<ResourceLocation> effectFiles,
		@Nullable Set<ResourceLocation> stateFiles, Set<ResourceLocation> savedDamageTypes, List<LoadError> errors) {
		this.file = file;
		this.side = side;
		this.registries = registries;
		this.functions = functions;
		this.types = types;
		this.keys = keys;
		this.tables = tables;
		this.packKeys = packKeys;
		this.particles = particles;
		this.particleFiles = particleFiles;
		this.effects = effects;
		this.effectFiles = effectFiles;
		this.stateFiles = stateFiles;
		this.savedDamageTypes = savedDamageTypes;
		this.errors = errors;
		push();
	}

	boolean savedDamageType(ResourceLocation id) {
		return savedDamageTypes.contains(id);
	}

	Map<ResourceLocation, ParticleFile> particles() {
		return particles;
	}

	Set<ResourceLocation> particleFiles() {
		return particleFiles;
	}

	Map<ResourceLocation, EffectFile> effects() {
		return effects;
	}

	Set<ResourceLocation> effectFiles() {
		return effectFiles;
	}

	@Nullable
	Set<ResourceLocation> stateFiles() {
		return stateFiles;
	}

	public boolean failed() {
		return failed;
	}

	public int frameSize() {
		return frameSize;
	}

	public Set<ScriptFunction> calls() {
		return calls;
	}

	public void allowCancel() {
		cancellable = true;
	}

	public int declareContext(String name, ValueType type) {
		return declare(name, type, true, new Where(file, ""));
	}

	public int declareLocal(String name, ValueType type) {
		return declare(name, type, false, new Where(file, ""));
	}

	public void broken(String name) {
		broken.add(name);
	}

	public ActionNode actions(Expr expr) {
		List<Expr> items = expr instanceof Expr.ListOf list ? list.items() : List.of(expr);
		List<ActionNode> actions = new ArrayList<>(items.size());
		List<Where> wheres = new ArrayList<>(items.size());
		for (int i = 0; i < items.size(); i++) {
			Expr item = items.get(i);
			int depth = scopes.size();
			try {
				actions.add(action(item, expr instanceof Expr.ListOf ? expr.where().index(i) : expr.where()));
				wheres.add(item.where());
			} catch (CompileException e) {
				// a loop that failed mid compile still has its scope pushed
				while (scopes.size() > depth) pop();
				if (item instanceof NodeSpec spec && spec.args().get("name") instanceof Expr.Literal name) broken.add(name.value().getAsString());
				report(e);
			}
		}
		ActionNode[] steps = actions.toArray(ActionNode[]::new);
		Where[] at = wheres.toArray(Where[]::new);
		return c -> {
			for (int i = 0; i < steps.length; i++) {
				c.step(at[i]);
				steps[i].run(c);
			}
		};
	}

	@Nullable
	public Node value(Expr expr, ValueType expected) {
		int depth = scopes.size();
		try {
			return shaped(compile(expr, expected, expr.where()), expr.where());
		} catch (CompileException e) {
			while (scopes.size() > depth) pop();
			report(e);
			return null;
		}
	}

	private void report(CompileException e) {
		failed = true;
		if (e.getMessage() != null) errors.add(new LoadError(e.where(), e.getMessage()));
	}

	private ActionNode action(Expr item, Where slot) {
		if (!(item instanceof NodeSpec spec)) throw new CompileException(blame(item, slot), "expected an action, but this is a value");
		Compiled compiled = node(spec, ValueType.ANY);
		if (compiled.node() instanceof ActionNode action) return action;
		ValueNode<?> value = asValue(compiled);
		return c -> value.eval(c);
	}

	// files only differ at override edges, then blame the override
	Where blame(Expr expr, Where slot) {
		return slot.file().equals(file) ? expr.where() : slot;
	}

	Compiled compile(Expr expr, ValueType expected, Where slot) {
		Where where = blame(expr, slot);
		Compiled compiled = switch (expr) {
			case NodeSpec spec -> {
				Compiled n = node(spec, expected);
				if (n.type() == null) throw new CompileException(where, Parser.shortId(spec.type()) +
					" does something but gives no value, so it can't go here");
				yield n;
			}
			case Expr.Literal literal -> literal(literal, expected, where);
			case Expr.Var var -> variable(var);
			case Expr.ListOf list -> list(list, expected, where);
			case Expr.MapOf map -> throw new CompileException(where, "missing \"type\"");
		};
		if (expected == ValueType.ENTITY_ID && compiled.type() == ValueType.STRING) compiled = asEntityId(compiled);
		if (!expected.accepts(compiled.type())) throw mismatch(where, expected,
			compiled.type() == ValueType.ANY ? "this could be anything" : "this is " + compiled.type().words(), compiled.type());
		return compiled;
	}

	private Compiled node(NodeSpec spec, ValueType expected) {
		NodeType type = ScriptRegistries.NODE_TYPES.get(spec.type());
		if (!type.side().runsOn(side)) {
			throw new CompileException(spec.where(), spec.type() + " only works on the " + type.side().name().toLowerCase(Locale.ROOT) + " side");
		}
		Args args = new Args(this, spec, type, expected);
		Node node = type.create(args);
		return new Compiled(node, type.output(args));
	}

	// text that is no id is nobody
	private static Compiled asEntityId(Compiled text) {
		ValueNode<?> value = asValue(text);
		return new Compiled((ValueNode<UUID>) c -> value.eval(c) instanceof String s
			? Objects.requireNonNullElse(DataKey.entityId(s), DataKey.NOBODY) : null, ValueType.ENTITY_ID);
	}

	private static Compiled literal(Expr.Literal literal, ValueType expected, Where where) {
		JsonPrimitive p = literal.value();
		boolean any = expected == ValueType.ANY;
		if (p.isNumber() && (any || expected == ValueType.NUMBER)) {
			double v = p.getAsDouble();
			return new Compiled((NumberNode) c -> v, ValueType.NUMBER);
		}
		if (p.isBoolean() && (any || expected == ValueType.BOOLEAN)) {
			boolean v = p.getAsBoolean();
			return new Compiled((BoolNode) c -> v, ValueType.BOOLEAN);
		}
		if (p.isString() && expected == ValueType.TEXT) {
			Component v = Component.literal(p.getAsString());
			return new Compiled((ValueNode<Component>) c -> v, ValueType.TEXT);
		}
		UUID id = p.isString() && expected == ValueType.ENTITY_ID ? DataKey.entityId(p.getAsString()) : null;
		if (id != null) return new Compiled((ValueNode<UUID>) c -> id, ValueType.ENTITY_ID);
		if (p.isString() && (any || expected == ValueType.STRING)) {
			String v = p.getAsString();
			return new Compiled((ValueNode<String>) c -> v, ValueType.STRING);
		}
		ValueType got = p.isNumber() ? ValueType.NUMBER : p.isBoolean() ? ValueType.BOOLEAN : ValueType.STRING;
		throw mismatch(where, expected, StringUtils.abbreviate(literal.value().toString(), 40) + " is " + got.words(), got);
	}

	private static CompileException mismatch(Where where, ValueType expected, String given, ValueType got) {
		String message = "needs " + expected.words() + ", but " + given;
		if (ValueType.ENTITY.accepts(got) && got.accepts(expected)) message += ". Put it in as_" + expected + " first";
		else if (got == ValueType.VEC3 && expected == ValueType.NUMBER) message += ". Vectors have their own math: vec_add, vec_subtract and vec_scale";
		else if (expected == ValueType.STRING) message += ". Put it in to_string first";
		return new CompileException(where, message);
	}

	private Compiled variable(Expr.Var var) {
		Var v = lookup(var.name(), var.where());
		int slot = v.slot();
		if (v.type() == ValueType.NUMBER) return new Compiled((NumberNode) c -> c.num(slot), v.type());
		if (v.type() == ValueType.BOOLEAN) return new Compiled((BoolNode) c -> c.num(slot) != 0, v.type());
		return new Compiled((ValueNode<Object>) c -> c.obj(slot), v.type());
	}

	private Compiled list(Expr.ListOf list, ValueType expected, Where where) {
		if (expected != ValueType.ANY && !expected.isList()) throw new CompileException(where, "needs " + expected.words() + ", but this is a list");
		ValueType want = expected.element();
		ValueNode<?>[] items = new ValueNode<?>[list.items().size()];
		ValueType element = null;
		for (int i = 0; i < items.length; i++) {
			Compiled item = compile(list.items().get(i), want, list.where().index(i));
			items[i] = asValue(item);
			element = element == null ? item.type() : ValueType.common(element, item.type());
		}
		ValueType type = ValueType.list(want != ValueType.ANY || element == null ? want : element);
		return new Compiled((ValueNode<List<Object>>) c -> {
			Object[] values = new Object[items.length];
			for (int i = 0; i < items.length; i++) {
				values[i] = items[i].eval(c);
			}
			return Arrays.asList(values);
		}, type);
	}

	int declare(String name, ValueType type, boolean readOnly, Where where) {
		Map<String, Var> scope = scopes.peek();
		if (scope.containsKey(name)) throw new CompileException(where, "'" + name + "' is already declared here");
		Var v = new Var(type, next++, readOnly);
		scope.put(name, v);
		frameSize = Math.max(frameSize, next);
		return v.slot();
	}

	Var lookup(String name, Where where) {
		for (Map<String, Var> scope : scopes) {
			Var v = scope.get(name);
			if (v != null) return v;
		}
		if (broken.contains(name)) throw new CompileException(where, null);
		String known = scopes.stream().flatMap(scope -> scope.keySet().stream()).distinct().sorted().map(var -> "$" + var).collect(Collectors.joining(", "));
		throw new CompileException(where, "there's no variable $" + name + " here" + (known.isEmpty() ? "" : ", only " + known));
	}

	boolean canCancel() {
		return cancellable;
	}

	ScriptFunction function(String name, Where where) {
		if (side == Side.COMMON) throw new CompileException(where, "can_start also runs on the player's client and can't call functions");
		ResourceLocation id = resolve(name, where);
		ScriptFunction function = functions.get(id);
		if (function == null) throw new CompileException(where, "unknown function '" + id + "'");
		calls.add(function);
		return function;
	}

	HolderLookup.Provider registries(Where where) {
		if (registries == null) throw new CompileException(where, "needs the world's registries, which these scripts were loaded without");
		return registries;
	}

	@Nullable
	ValueType valueType(String name, Where where) {
		if (side == Side.COMMON && ValueType.id(ValueType.base(name), where.file().getNamespace()) != null)
			throw new CompileException(where, "can_start also runs on the player's client and can't use data types");
		return ValueType.parse(name, where.file().getNamespace(), types);
	}

	ValueType objectType(String name, Where where) {
		ResourceLocation id = resolve(name, where);
		ValueType type = types.get(id);
		if (type == null) throw new CompileException(where,
			"unknown data type '" + id + "', declare it in data/" + id.getNamespace() + "/ucm/types/" + id.getPath() + ".json");
		return type;
	}

	DataKey dataKey(String name, Where where) {
		ResourceLocation id = resolve(name, where);
		DataKey key = keys.get(id);
		if (key == null) throw new CompileException(where,
			"unknown data key '" + id + "', declare it in data/" + id.getNamespace() + "/ucm/data/" + id.getPath() + ".json");
		return key;
	}

	Table table(String name, Where where) {
		ResourceLocation id = resolve(name, where);
		Table table = tables.get(id);
		if (table == null) throw new CompileException(where,
			"unknown table '" + id + "', declare it in data/" + id.getNamespace() + "/ucm/tables/" + id.getPath() + ".json");
		return table;
	}

	ResourceLocation packKey(String name, Where where) {
		ResourceLocation id = resolve(name, where);
		if (!packKeys.contains(id)) throw new CompileException(where, PackKey.unknown(id));
		return id;
	}

	private static ResourceLocation resolve(String name, Where where) {
		return name.indexOf(':') < 0 ? ResourceLocation.fromNamespaceAndPath(where.file().getNamespace(), name) : ResourceLocation.parse(name);
	}

	void push() {
		scopes.push(new HashMap<>());
		scopeStarts.push(next);
	}

	void pop() {
		scopes.pop();
		next = scopeStarts.pop();
	}

	static NumberNode asNumber(Compiled compiled, Where where) {
		if (compiled.node() instanceof NumberNode n) return n;
		ValueNode<?> v = (ValueNode<?>) compiled.node();
		return c -> {
			if (v.eval(c) instanceof Number n) return n.doubleValue();
			throw new ScriptException("expected a number, but the value is empty", where);
		};
	}

	static BoolNode asBool(Compiled compiled, Where where) {
		if (compiled.node() instanceof BoolNode b) return b;
		ValueNode<?> v = (ValueNode<?>) compiled.node();
		return c -> {
			if (v.eval(c) instanceof Boolean b) return b;
			throw new ScriptException("expected true or false, but the value is empty", where);
		};
	}

	static ValueNode<?> asValue(Compiled compiled) {
		if (compiled.node() instanceof NumberNode n) return c -> n.eval(c);
		if (compiled.node() instanceof BoolNode b) return c -> b.eval(c);
		return (ValueNode<?>) compiled.node();
	}

	static Node shaped(Compiled compiled, Where where) {
		if (compiled.type() == ValueType.NUMBER) return asNumber(compiled, where);
		if (compiled.type() == ValueType.BOOLEAN) return asBool(compiled, where);
		return asValue(compiled);
	}

	record Compiled(Node node, @Nullable ValueType type) {
	}

	public record Var(ValueType type, int slot, boolean readOnly) {
	}
}
