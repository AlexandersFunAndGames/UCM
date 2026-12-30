package com.alexander.ucm.script.node;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.molang.MolangBlocks;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.Property;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;

public final class Nodes {
	private static final Map<ResourceLocation, String> CATEGORIES = new HashMap<>();

	// only for the formula window. not in the registry, so no script can name them
	private static final Map<ResourceLocation, NodeType> FORMULAS = new LinkedHashMap<>();

	static {
		MolangBlocks.register(category -> in(category, FORMULAS::put));
	}

	public static Map<ResourceLocation, NodeType> formulas() {
		return Collections.unmodifiableMap(FORMULAS);
	}

	public static void register(BiConsumer<ResourceLocation, NodeType> registry) {
		Logic.register(in("logic", registry));
		Maths.register(in("math", registry));
		Flow.register(in("flow", registry));
		Text.register(in("text", registry));
		Lists.register(in("lists", registry));
		Maps.register(in("maps", registry));
		Properties.register(in("properties", registry));
		Vectors.register(in("vectors", registry));
		Entities.register(in("entities", registry));
		Combat.register(in("combat", registry));
		Navigation.register(in("ai", registry));
		Memories.register(in("ai", registry));
		DataObjects.register(in("data", registry));
		StoredData.register(in("data", registry));
		Tables.register(in("data", registry));
		BlockStates.register(in("data", registry));
		World.register(in("data", registry));
		ItemStacks.register(in("data", registry));
		Nbt.register(in("data", registry));
		Modifiers.register(in("modifiers", registry));
		Effects.register(in("effects", registry));
		StateBlocks.register(in("states", registry));
	}

	public static String category(ResourceLocation id) {
		return CATEGORIES.getOrDefault(id, id.getNamespace());
	}

	private static BiConsumer<String, NodeType> in(String category, BiConsumer<ResourceLocation, NodeType> registry) {
		return (path, type) -> {
			ResourceLocation id = Constants.id(path);
			CATEGORIES.put(id, category);
			registry.accept(id, type);
		};
	}

	public static void properties(BiConsumer<ResourceLocation, Property> registry) {
		BiConsumer<String, Property> p = (path, property) -> registry.accept(Constants.id(path), property);
		Vectors.properties(p);
		Entities.properties(p);
		World.properties(p);
		ItemStacks.properties(p);
	}

	private Nodes() {
	}
}
