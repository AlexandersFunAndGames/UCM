package com.alexander.ucm.editor.model;

import com.alexander.ucm.Constants;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.compile.Parser;
import com.alexander.ucm.script.node.Nodes;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Block implements Slot {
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
		Map<String, Slot> inputs = new LinkedHashMap<>();
		for (NodeType.Input input : ScriptRegistries.NODE_TYPES.get(typeId).inputs()) {
			if (input.fallback() != null) inputs.put(input.name(), new Literal(input.fallback()));
			else if (input.name().equals("of")) inputs.put("of", new Var("this"));
			else if (input.required() && input.kind() == NodeType.InputKind.ACTIONS) inputs.put(input.name(), new ListOf(new ArrayList<>()));
		}
		return new Block(typeId.getNamespace().equals(Constants.MOD_ID) ? typeId.getPath() : typeId.toString(), inputs, null, null);
	}

	public static Map<String, List<ResourceLocation>> palette() {
		Map<String, List<ResourceLocation>> groups = new LinkedHashMap<>();
		for (NodeType type : ScriptRegistries.NODE_TYPES) {
			ResourceLocation id = ScriptRegistries.NODE_TYPES.getKey(type);
			groups.computeIfAbsent(Nodes.category(id), category -> new ArrayList<>()).add(id);
		}
		return groups;
	}

	@Nullable
	static Block decode(JsonObject json) {
		if (!(json.get("type") instanceof JsonPrimitive name) || !name.isString()) return null;
		ResourceLocation typeId = Parser.id(name.getAsString());
		NodeType nodeType = typeId == null ? null : ScriptRegistries.NODE_TYPES.get(typeId);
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
		return ScriptRegistries.NODE_TYPES.get(typeId());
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
