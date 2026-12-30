package com.alexander.ucm.script.compile;

import com.alexander.ucm.effect.EffectFile;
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
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.store.DataKey;
import com.alexander.ucm.store.Table;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

public final class Args {
	private static final Set<ValueType> NEVER_EMPTY = Set.of(ValueType.VEC3, ValueType.BLOCK_STATE, ValueType.LEVEL, ValueType.ITEM_STACK,
		ValueType.CHUNK, ValueType.WORLD, ValueType.STRING, ValueType.NBT);

	private final Compiler compiler;
	private final NodeSpec spec;
	private final NodeType type;
	private final ValueType expected;
	private final Map<String, Compiler.Compiled> compiled = new HashMap<>();

	Args(Compiler compiler, NodeSpec spec, NodeType type, ValueType expected) {
		this.compiler = compiler;
		this.spec = spec;
		this.type = type;
		this.expected = expected;
	}

	public ValueType expected() {
		return expected;
	}

	public Where where() {
		return spec.where();
	}

	public Where where(String input) {
		Expr e = spec.args().get(input);
		Where slot = spec.where().child(input);
		return e == null ? slot : compiler.blame(e, slot);
	}

	public Map<String, Where> wheres() {
		return type.inputs().stream().collect(Collectors.toMap(NodeType.Input::name, input -> where(input.name())));
	}

	public CompileException error(String message) {
		return new CompileException(spec.where(), message);
	}

	public CompileException error(String input, String message) {
		return new CompileException(where(input), message);
	}

	public boolean has(String input) {
		return spec.args().containsKey(input) || type.input(input).fallback() != null;
	}

	public NumberNode number(String input) {
		return Compiler.asNumber(get(input, ValueType.NUMBER), where(input));
	}

	public BoolNode bool(String input) {
		return Compiler.asBool(get(input, ValueType.BOOLEAN), where(input));
	}

	public ValueNode<?> value(String input) {
		return value(input, type.input(input).type());
	}

	public ValueNode<?> value(String input, ValueType want) {
		ValueNode<?> value = nullable(input, want);
		if (!want.isList() && !want.isMap() && !ValueType.OBJECT.accepts(want) && !NEVER_EMPTY.contains(want)) return value;
		Where where = where(input);
		return (ValueNode<Object>) c -> {
			Object v = value.eval(c);
			if (v == null) throw new ScriptException("expected " + want.words() + ", but the value is empty", where);
			return v;
		};
	}

	// $this when the input is left out
	public ValueNode<?> valueOrThis(String input) {
		if (has(input)) return value(input);
		Where where = where(input);
		return Compiler.asValue(compiler.compile(new Expr.Var("this", where), type.input(input).type(), where));
	}

	// for variables and memories, an empty value is fine there
	public ValueNode<?> nullable(String input, ValueType want) {
		return Compiler.asValue(get(input, want));
	}

	public Node node(String input, ValueType want) {
		return Compiler.shaped(get(input, want), where(input));
	}

	public ValueType type(String input) {
		return get(input, type.input(input).type()).type();
	}

	public ActionNode actions(String input) {
		compiler.push();
		ActionNode actions = compiler.actions(spec.args().get(input));
		compiler.pop();
		return actions;
	}

	// no scope of their own, for blocks that read the variables afterwards
	public ActionNode statements(String input) {
		return compiler.actions(spec.args().get(input));
	}

	public String name(String input) {
		return ((Expr.Literal) spec.args().get(input)).value().getAsString();
	}

	@Nullable
	public String literal(String input) {
		return spec.args().get(input) instanceof Expr.Literal literal && literal.value().isString() ? literal.value().getAsString() : null;
	}

	public ResourceLocation id(String input) {
		return Parser.id(name(input));
	}

	public ResourceLocation vanillaId(String input) {
		ResourceLocation id = ResourceLocation.tryParse(name(input));
		if (id == null) throw new CompileException(where(input), "'" + name(input) + "' isn't a valid id");
		return id;
	}

	public <T> Predicate<Holder<T>> idOrTag(String input, Registry<T> registry) {
		Where where = where(input);
		String text = literal(input);
		if (text == null) throw new CompileException(where, "expected a fixed id or #tag, not a block or variable");
		boolean tag = text.startsWith("#");
		ResourceLocation id = ResourceLocation.tryParse(tag ? text.substring(1) : text);
		if (id == null) throw new CompileException(where, "'" + text + "' isn't a valid id");
		if (tag) {
			TagKey<T> key = TagKey.create(registry.key(), id);
			return holder -> holder.is(key);
		}
		T value = registry.getOptional(id).orElseThrow(() -> new CompileException(where, "unknown id '" + id + "'"));
		return holder -> holder.value() == value;
	}

	public Map<String, Expr> map(String input) {
		return spec.args().get(input) instanceof Expr.MapOf map ? map.entries() : Map.of();
	}

	public Node arg(String input, String key, ValueType want) {
		Expr.MapOf map = (Expr.MapOf) spec.args().get(input);
		Expr expr = map.entries().get(key);
		return Compiler.shaped(compiler.compile(expr, want, map.where().child(key)), expr.where());
	}

	public ValueNode<?> value(Expr expr) {
		return Compiler.asValue(compiler.compile(expr, ValueType.ANY, expr.where()));
	}

	public void push() {
		compiler.push();
	}

	public void pop() {
		compiler.pop();
	}

	// -1 when the name input is left out without a default
	public int declare(String input, ValueType varType) {
		if (!has(input)) return -1;
		Expr.Literal name = (Expr.Literal) expr(input);
		return compiler.declare(name.value().getAsString(), varType, false, name.where());
	}

	public int local(String name) {
		return compiler.declare(name, type.locals().get(name), true, spec.where());
	}

	public Compiler.Var variable(String input) {
		return compiler.lookup(name(input), spec.args().get(input).where());
	}

	public boolean canCancel() {
		return compiler.canCancel();
	}

	public ScriptFunction function(String input) {
		return compiler.function(name(input), spec.args().get(input).where());
	}

	public HolderLookup.Provider registries() {
		return compiler.registries(spec.where());
	}

	public boolean savedDamageType(ResourceLocation id) {
		return compiler.savedDamageType(id);
	}

	public Map<ResourceLocation, ParticleFile> particles() {
		return compiler.particles();
	}

	public Set<ResourceLocation> particleFiles() {
		return compiler.particleFiles();
	}

	public Map<ResourceLocation, EffectFile> effects() {
		return compiler.effects();
	}

	public Set<ResourceLocation> effectFiles() {
		return compiler.effectFiles();
	}

	@Nullable
	public Set<ResourceLocation> stateFiles() {
		return compiler.stateFiles();
	}

	@Nullable
	public ValueType valueType(String input) {
		return compiler.valueType(name(input), spec.args().get(input).where());
	}

	public ValueType objectType(String input) {
		return compiler.objectType(name(input), spec.args().get(input).where());
	}

	public DataKey dataKey(String input) {
		return compiler.dataKey(name(input), spec.args().get(input).where());
	}

	public Table table(String input) {
		return compiler.table(name(input), spec.args().get(input).where());
	}

	public ResourceLocation packKey(String input) {
		return compiler.packKey(name(input), spec.args().get(input).where());
	}

	private Compiler.Compiled get(String input, ValueType want) {
		Compiler.Compiled c = compiled.get(input);
		// cached as a looser type, recompile so the narrow one is checked
		if (c == null || !want.accepts(c.type())) {
			c = compiler.compile(expr(input), want, where(input));
			compiled.put(input, c);
		}
		return c;
	}

	private Expr expr(String input) {
		Expr e = spec.args().get(input);
		if (e != null) return e;
		NodeType.Input in = type.input(input);
		if (in.fallback() == null) throw error("missing input '" + input + "'");
		return new Expr.Literal(in.fallback(), where(input));
	}
}
