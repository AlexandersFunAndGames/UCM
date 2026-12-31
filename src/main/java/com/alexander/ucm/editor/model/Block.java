package com.alexander.ucm.editor.model;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.Property;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.Parser;
import com.alexander.ucm.script.node.Nodes;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public final class Block implements Slot {
	private static final ResourceLocation CUSTOM_PARTICLE = Constants.id("custom_particle");
	private static final Map<String, String> VECTOR_MATH = Map.of("add", "vec_add", "subtract", "vec_subtract", "multiply", "vec_scale");

	private final String type;
	private final Map<String, Slot> inputs;
	@Nullable
	private String id;
	@Nullable
	private JsonObject meta;

	private Block(String type, Map<String, Slot> inputs, @Nullable String id, @Nullable JsonObject meta) {
		this.type = type;
		this.inputs = inputs;
		this.id = id;
		this.meta = meta;
	}

	public static Block create(ResourceLocation typeId) {
		return create(typeId, name -> null);
	}

	// variables gives the type of a name in the file the block goes into, null if it isn't there
	public static Block create(ResourceLocation typeId, Function<String, ValueType> variables) {
		Map<String, Slot> inputs = new LinkedHashMap<>();
		for (NodeType.Input input : type(typeId).inputs()) {
			// booleans show their default without writing it
			if (input.fallback() != null && !input.fallback().isBoolean()) inputs.put(input.name(), new Literal(input.fallback()));
			else if (input.required() && input.kind() == NodeType.InputKind.ACTIONS) inputs.put(input.name(), new ListOf(new ArrayList<>()));
			else {
				String name = input.name().equals("of") ? "this" : input.type() == ValueType.LEVEL ? "level" : null;
				ValueType type = name == null ? null : variables.apply(name);
				if (type == ValueType.ANY || type != null && input.type().accepts(type)) inputs.put(input.name(), new Var(name));
			}
		}
		return new Block(Parser.shortId(typeId), inputs, null, null);
	}

	@Nullable
	public static Block around(Block block, Slot old, Function<String, ValueType> variables) {
		if (old instanceof Block action && action.nodeType().isAction()) return null;
		ValueType type = type(old, variables);
		String vectors = type == ValueType.VEC3 ? VECTOR_MATH.get(block.type) : null;
		Block outer = vectors == null ? block : create(Constants.id(vectors));
		List<NodeType.Input> free = outer.nodeType().inputs().stream()
			.filter(input -> input.kind() == NodeType.InputKind.VALUE && input.ids() == null)
			// a prefilled $level gives way to the level that was there
			.filter(input -> !outer.inputs.containsKey(input.name())
				|| type == ValueType.LEVEL && new Var("level").equals(outer.inputs.get(input.name())))
			.filter(input -> type == ValueType.ANY || input.type().accepts(type))
			.toList();
		if (free.isEmpty()) return null;
		NodeType.Input into = free.stream().filter(input -> (input.type() == ValueType.ANY) == (type == ValueType.ANY)).findFirst().orElse(free.getFirst());
		outer.inputs.put(into.name(), old);
		return outer;
	}

	private static ValueType type(Slot slot, Function<String, ValueType> variables) {
		return switch (slot) {
			case Block block when block.property() != null -> block.property().type();
			case Block block -> block.nodeType().declaredOutput();
			case Var var -> variables.apply(var.name());
			default -> ValueType.ANY;
		};
	}

	@Nullable
	public Property property() {
		NodeType.Input input = nodeType().input("property");
		if (input == null || input.ids() != IdKind.PROPERTY || !(inputs.get("property") instanceof Literal name)) return null;
		ResourceLocation property = Parser.id(name.value().getAsString());
		return property == null ? null : ScriptRegistries.PROPERTIES.get(property);
	}

	public static int depth(@Nullable Slot slot) {
		return switch (slot) {
			case Block block -> 1 + deepest(block.inputs.values());
			case ListOf list -> deepest(list.items());
			case MapOf map -> deepest(map.entries().values());
			case null, default -> 0;
		};
	}

	private static int deepest(Collection<Slot> slots) {
		return slots.stream().mapToInt(Block::depth).max().orElse(0);
	}

	@Nullable
	private static NodeType type(ResourceLocation id) {
		NodeType formula = Nodes.formulas().get(id);
		return formula != null ? formula : ScriptRegistries.NODE_TYPES.get(id);
	}

	static Map<ResourceLocation, NodeType> types(ScriptFile.Kind kind) {
		if (kind == ScriptFile.Kind.FORMULA) return Nodes.formulas();
		Map<ResourceLocation, NodeType> types = new LinkedHashMap<>();
		for (NodeType type : ScriptRegistries.NODE_TYPES) types.put(ScriptRegistries.NODE_TYPES.getKey(type), type);
		return types;
	}

	public static Map<String, List<ResourceLocation>> palette(ScriptFile.Kind kind) {
		Map<String, List<ResourceLocation>> groups = new LinkedHashMap<>();
		for (ResourceLocation id : types(kind).keySet()) {
			// old files with it still work, it comes back once particles run on blocks
			if (id.equals(CUSTOM_PARTICLE)) continue;
			groups.computeIfAbsent(Nodes.category(id), category -> new ArrayList<>()).add(id);
		}
		return groups;
	}

	@Nullable
	public static Block parse(String text) {
		if (text.length() > EditorFiles.MAX_JSON) return null;
		try {
			return ScriptFile.read(text) instanceof JsonObject object ? decode(object) : null;
		} catch (JsonParseException e) {
			return null;
		}
	}

	@Nullable
	static Block decode(JsonObject json) {
		if (!(json.get("type") instanceof JsonPrimitive name) || !name.isString()) return null;
		ResourceLocation typeId = Parser.id(name.getAsString());
		NodeType nodeType = typeId == null ? null : type(typeId);
		if (nodeType == null) return null;

		String id = null;
		JsonObject meta = null;
		Map<String, Slot> inputs = new LinkedHashMap<>();
		for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
			String key = entry.getKey();
			switch (key) {
				case "type" -> {
				}
				case "id" -> {
					if (!(entry.getValue() instanceof JsonPrimitive p) || !p.isString()) return null;
					id = p.getAsString();
				}
				case "meta" -> {
					if (!(entry.getValue() instanceof JsonObject m)) return null;
					meta = m;
				}
				default -> {
					NodeType.Input input = nodeType.input(key);
					if (input == null) return null;
					inputs.put(key, Slot.decode(entry.getValue(), input.kind()));
				}
			}
		}
		return new Block(name.getAsString(), inputs, id, meta);
	}

	public String type() {
		return type;
	}

	public ResourceLocation typeId() {
		return Parser.id(type);
	}

	public NodeType nodeType() {
		return type(typeId());
	}

	public Map<String, Slot> inputs() {
		return inputs;
	}

	@Nullable
	public String id() {
		return id;
	}

	public void setId(@Nullable String id) {
		this.id = id;
	}

	@Nullable
	public JsonObject meta() {
		return meta;
	}

	public void setMeta(@Nullable JsonObject meta) {
		this.meta = meta;
	}

	@Override
	public JsonElement encode() {
		JsonObject object = new JsonObject();
		object.addProperty("type", type);
		if (id != null) object.addProperty("id", id);
		inputs.forEach((name, slot) -> object.add(name, slot.encode()));
		if (meta != null) object.add("meta", meta);
		return object;
	}
}
