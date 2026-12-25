package com.alexander.ucm.mixin;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;
import java.util.Set;

@Mixin(KeyMapping.class)
public interface KeyMappingAccessor {
	@Accessor("clickCount")
	int ucm$getClickCount();

	// vanilla never removes keys from ALL, pack keys have to be taken out by hand
	@Accessor("ALL")
	static Map<String, KeyMapping> ucm$getAll() {
		throw new AssertionError();
	}

	@Accessor("CATEGORIES")
	static Set<String> ucm$getCategories() {
		throw new AssertionError();
	}
}
