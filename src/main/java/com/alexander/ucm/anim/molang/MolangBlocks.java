package com.alexander.ucm.anim.molang;

import com.alexander.ucm.anim.molang.MolangNode.Assign;
import com.alexander.ucm.anim.molang.MolangNode.Binary;
import com.alexander.ucm.anim.molang.MolangNode.Call;
import com.alexander.ucm.anim.molang.MolangNode.Coalesce;
import com.alexander.ucm.anim.molang.MolangNode.Negate;
import com.alexander.ucm.anim.molang.MolangNode.Not;
import com.alexander.ucm.anim.molang.MolangNode.Num;
import com.alexander.ucm.anim.molang.MolangNode.Operator;
import com.alexander.ucm.anim.molang.MolangNode.Query;
import com.alexander.ucm.anim.molang.MolangNode.Ternary;
import com.alexander.ucm.anim.molang.MolangNode.Variable;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.Node;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.compile.Args;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.alexander.ucm.script.node.Nodes;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import static com.alexander.ucm.script.ValueType.NUMBER;

// a formula as blocks, {"value": ...} or {"statements": [...]}
public final class MolangBlocks {
	private static final Pattern NAME = Pattern.compile("[\\p{L}\\p{Nd}_.]+");
	private static final List<Group> GROUPS = List.of(
		new Group("number_function", IdKind.MOLANG_NUMBER, List.of("value"),
			List.of("abs", "floor", "ceil", "round", "trunc", "sqrt", "exp", "ln", "min_angle", "hermite_blend")),
		new Group("angle_function", IdKind.MOLANG_ANGLE, List.of("value"), List.of("sin", "cos", "asin", "acos", "atan")),
		new Group("pair_function", IdKind.MOLANG_PAIR, List.of("a", "b"), List.of("min", "max", "mod", "pow", "atan2")),
		new Group("clamp", null, List.of("value", "min", "max"), List.of("clamp")),
		new Group("blend", IdKind.MOLANG_BLEND, List.of("from", "to", "amount"), List.of("lerp", "lerprotate")),
		new Group("random", IdKind.MOLANG_RANDOM, List.of("min", "max"), List.of("random", "random_integer")),
		new Group("dice", IdKind.MOLANG_DICE, List.of("count", "min", "max"), List.of("die_roll", "die_roll_integer")),
		new Group("pi", null, List.of(), List.of("pi")));

	private final ResourceLocation file;
	private final Predicate<ResourceLocation> custom;
	private final List<LoadError> errors;

	private MolangBlocks(ResourceLocation file, Predicate<ResourceLocation> custom, List<LoadError> errors) {
		this.file = file;
		this.custom = custom;
		this.errors = errors;
	}

	public static void register(Function<String, BiConsumer<String, NodeType>> category) {
		BiConsumer<String, NodeType> math = category.apply("math"), logic = category.apply("logic"), flow = category.apply("flow");
		category.apply("properties").accept("molang.query", value().id("query", IdKind.MOLANG_QUERY).build(MolangBlocks::never));
		category.apply("data").accept("molang.variable", value().name("name").build(MolangBlocks::never));
		category.apply("data").accept("molang.temp", value().name("name").build(MolangBlocks::never));

		for (Operator operator : Operator.values()) {
			BiConsumer<String, NodeType> in = operator.precedence() >= Operator.ADD.precedence() ? math : logic;
			in.accept("molang." + path(operator), value().in("a", NUMBER).in("b", NUMBER).build(MolangBlocks::never));
		}
		math.accept("molang.negate", value().in("value", NUMBER).build(MolangBlocks::never));
		for (Group group : GROUPS) {
			NodeType.Builder type = value();
			if (group.kind != null) type.id("function", group.kind);
			group.inputs.forEach(input -> type.in(input, NUMBER));
			math.accept("molang." + group.block, type.build(MolangBlocks::never));
		}
		logic.accept("molang.not", value().in("value", NUMBER).build(MolangBlocks::never));
		logic.accept("molang.if", value().in("condition", NUMBER).in("then", NUMBER).optional("else", NUMBER).build(MolangBlocks::never));
		logic.accept("molang.or_else", value().in("value", NUMBER).in("fallback", NUMBER).build(MolangBlocks::never));

		// setting gives the value back, so it fits a lone formula too
		flow.accept("molang.set_variable", value().name("name").in("value", NUMBER).acts().build(MolangBlocks::never));
		flow.accept("molang.set_temp", value().name("name").in("value", NUMBER).acts().build(MolangBlocks::never));
		flow.accept("molang.return", NodeType.action().in("value", NUMBER).build(MolangBlocks::never));
		flow.accept("molang.run", NodeType.action().in("value", NUMBER).build(MolangBlocks::never));
	}

	private static NodeType.Builder value() {
		return NodeType.value(NUMBER);
	}

	private static Node never(Args args) {
		throw new UnsupportedOperationException("Formula blocks don't run");
	}

	public static boolean isName(String name) {
		return NAME.matcher(name).matches();
	}

	public static List<String> queries() {
		return Queries.NAMES;
	}

	public static List<String> functions(IdKind kind) {
		return GROUPS.stream().filter(group -> group.kind == kind).findFirst().orElseThrow().functions;
	}

	private static String path(Operator operator) {
		return switch (operator) {
			case OR -> "or";
			case AND -> "and";
			case EQUAL -> "equals";
			case NOT_EQUAL -> "not_equals";
			case LESS -> "less";
			case MORE -> "greater";
			case AT_MOST -> "less_equal";
			case AT_LEAST -> "greater_equal";
			case ADD -> "add";
			case SUBTRACT -> "subtract";
			case MULTIPLY -> "multiply";
			case DIVIDE -> "divide";
		};
	}

	public static JsonObject write(Molang formula) {
		JsonObject file = new JsonObject();
		List<MolangNode> statements = formula.statements();
		if (statements.size() == 1 && formula.returns(0)) {
			file.add("value", block(statements.getFirst()));
			return file;
		}
		JsonArray list = new JsonArray();
		for (int i = 0; i < statements.size(); i++) {
			MolangNode statement = statements.get(i);
			if (statement instanceof Assign) list.add(block(statement));
			else list.add(block(formula.returns(i) ? "return" : "run", "value", block(statement)));
		}
		file.add("statements", list);
		return file;
	}

	private static JsonElement block(MolangNode node) {
		return switch (node) {
			// through the text, a float that is too big has no digits of its own
			case Num num -> num.word() != null ? new JsonPrimitive(Boolean.parseBoolean(num.word())) : new JsonPrimitive(new BigDecimal(num.text()));
			case Query query -> block("query", "query", new JsonPrimitive(query.name()));
			case Variable variable -> block(variable.temp() ? "temp" : "variable", "name", new JsonPrimitive(variable.name()));
			case Negate(Num num) when num.word() == null && num.value() != 0 -> new JsonPrimitive(new BigDecimal(num.text()).negate());
			case Negate negate -> block("negate", "value", block(negate.value()));
			case Not not -> block("not", "value", block(not.value()));
			case Binary binary -> {
				JsonObject block = block(path(binary.operator()), "a", block(binary.left()));
				block.add("b", block(binary.right()));
				yield block;
			}
			case Ternary ternary -> {
				JsonObject block = block("if", "condition", block(ternary.condition()));
				block.add("then", block(ternary.yes()));
				if (ternary.no() != null) block.add("else", block(ternary.no()));
				yield block;
			}
			case Coalesce coalesce -> {
				JsonObject block = block("or_else", "value", block(coalesce.left()));
				block.add("fallback", block(coalesce.right()));
				yield block;
			}
			case Assign assign -> {
				JsonObject block = block(assign.target().temp() ? "set_temp" : "set_variable", "name", new JsonPrimitive(assign.target().name()));
				block.add("value", block(assign.value()));
				yield block;
			}
			case Call call -> {
				Group group = GROUPS.stream().filter(g -> g.functions.contains(call.name())).findFirst().orElseThrow();
				JsonObject block = new JsonObject();
				block.addProperty("type", "molang." + group.block);
				if (group.kind != null) block.addProperty("function", call.name());
				for (int i = 0; i < group.inputs.size(); i++) block.add(group.inputs.get(i), block(call.args().get(i)));
				yield block;
			}
		};
	}

	private static JsonObject block(String type, String input, JsonElement value) {
		JsonObject block = new JsonObject();
		block.addProperty("type", "molang." + type);
		block.add(input, value);
		return block;
	}

	// null when there are errors, their paths are the ones of the blocks
	@Nullable
	public static String read(ResourceLocation file, JsonObject json, Predicate<ResourceLocation> customQueries, List<LoadError> errors) {
		MolangBlocks reader = new MolangBlocks(file, customQueries, errors);
		int before = errors.size();
		List<MolangNode> statements = new ArrayList<>();
		boolean[] returns;
		if (json.get("statements") instanceof JsonArray list && !list.isEmpty()) {
			returns = new boolean[list.size()];
			for (int i = 0; i < list.size(); i++) statements.add(reader.statement(list.get(i), "statements[" + i + "]", returns, i));
		} else {
			returns = new boolean[]{true};
			if (json.has("statements")) reader.fail("statements", "add at least one line");
			else statements.add(reader.top(json.get("value"), "value"));
		}
		return errors.size() > before ? null : Molang.text(statements, returns);
	}

	private MolangNode statement(JsonElement json, String path, boolean[] returns, int i) {
		String type = type(json);
		if (type != null && (type.equals("return") || type.equals("run"))) {
			returns[i] = type.equals("return");
			return input(json.getAsJsonObject(), path, "value");
		}
		if (type != null && type.startsWith("set_")) return top(json, path);
		return fail(path, "a value can't be a line of its own, put it in Return or Run");
	}

	// the only places a variable can be set
	private MolangNode top(@Nullable JsonElement json, String path) {
		String type = type(json);
		if (type == null || !type.startsWith("set_")) return node(json, path);
		JsonObject block = json.getAsJsonObject();
		String name = name(block, path, "name");
		MolangNode value = input(block, path, "value");
		return new Assign(new Variable(type.equals("set_temp"), name, 0), value);
	}

	// without the molang. part, null if it isn't a formula block
	@Nullable
	private static String type(@Nullable JsonElement json) {
		if (!(json instanceof JsonObject block && block.get("type") instanceof JsonPrimitive name)) return null;
		ResourceLocation id = Parser.id(name.getAsString());
		return id != null && Nodes.formulas().containsKey(id) ? id.getPath().substring("molang.".length()) : null;
	}

	private MolangNode input(JsonObject block, String path, String input) {
		return node(block.get(input), path + "." + input);
	}

	private String name(JsonObject block, String path, String input) {
		if (block.get(input) instanceof JsonPrimitive p && isName(p.getAsString())) return p.getAsString();
		fail(path + "." + input, block.has(input) ? "names use letters, digits, _ and ." : "needs a name");
		return "";
	}

	private MolangNode node(@Nullable JsonElement json, String path) {
		if (json == null) return fail(path, "this slot is empty");
		if (json instanceof JsonPrimitive p) {
			if (p.isBoolean()) return new Num(p.getAsBoolean() ? 1 : 0, p.getAsString());
			return p.isNumber() ? new Num(p.getAsFloat(), null) : fail(path, "needs a number or a block");
		}
		String type = type(json);
		if (type == null) return fail(path, "needs a number or a formula block");
		JsonObject block = json.getAsJsonObject();
		return switch (type) {
			case "query" -> query(block, path);
			case "variable", "temp" -> new Variable(type.equals("temp"), name(block, path, "name"), 0);
			case "negate" -> new Negate(input(block, path, "value"));
			case "not" -> new Not(input(block, path, "value"));
			case "if" -> new Ternary(input(block, path, "condition"), input(block, path, "then"),
				block.has("else") ? input(block, path, "else") : null);
			case "or_else" -> new Coalesce(input(block, path, "value"), input(block, path, "fallback"));
			case "set_variable", "set_temp" -> fail(path, "setting a variable can't go inside another block");
			case "return", "run" -> fail(path, "this block only goes in the list of lines");
			default -> {
				for (Operator operator : Operator.values()) {
					if (path(operator).equals(type)) yield new Binary(operator, input(block, path, "a"), input(block, path, "b"));
				}
				yield call(block, path, type);
			}
		};
	}

	private MolangNode query(JsonObject block, String path) {
		String name = name(block, path, "query");
		if (name.isEmpty()) return new Num(0, null);
		String lower = name.toLowerCase(Locale.ROOT);
		if (!Molang.isBuiltIn(lower) && !Molang.isQuery(lower, file.getNamespace(), custom)) return fail(path + ".query", "unknown query 'q." + name + "'");
		return new Query(name, null);
	}

	private MolangNode call(JsonObject block, String path, String type) {
		Group group = GROUPS.stream().filter(g -> g.block.equals(type)).findFirst().orElseThrow();
		String function = group.functions.getFirst();
		if (group.kind != null) {
			function = name(block, path, "function");
			if (!function.isEmpty() && !group.functions.contains(function)) fail(path + ".function", "pick a function from the list");
		}
		List<MolangNode> args = group.inputs.stream().map(input -> input(block, path, input)).toList();
		return new Call(function, args, null);
	}

	// stands in so the rest still gets checked
	private MolangNode fail(String path, String message) {
		errors.add(new LoadError(file, path, message));
		return new Num(0, null);
	}

	private record Group(String block, @Nullable IdKind kind, List<String> inputs, List<String> functions) {
	}
}
