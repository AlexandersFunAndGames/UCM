package com.alexander.ucm.script.node;

import com.alexander.ucm.Constants;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.Property;
import net.minecraft.resources.ResourceLocation;

import java.util.function.BiConsumer;

public final class Nodes {
	public static void register(BiConsumer<ResourceLocation, NodeType> registry) {
		BiConsumer<String, NodeType> r = (path, type) -> registry.accept(Constants.id(path), type);
		Logic.register(r);
		Maths.register(r);
		Flow.register(r);
		Text.register(r);
		Lists.register(r);
		Properties.register(r);
		Vectors.register(r);
		Entities.register(r);
		StoredData.register(r);
		Modifiers.register(r);
		Effects.register(r);
	}

	public static void properties(BiConsumer<ResourceLocation, Property> registry) {
		BiConsumer<String, Property> p = (path, property) -> registry.accept(Constants.id(path), property);
		Vectors.properties(p);
		Entities.properties(p);
	}

	private Nodes() {
	}
}
