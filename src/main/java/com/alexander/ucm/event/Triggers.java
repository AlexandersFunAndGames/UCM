package com.alexander.ucm.event;

import com.alexander.ucm.Constants;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.ValueType;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import java.util.function.BiConsumer;

public final class Triggers {
	public static final ResourceKey<Registry<Trigger>> KEY = ResourceKey.createRegistryKey(Constants.id("trigger"));
	public static final Registry<Trigger> REGISTRY = PlatformHelper.getInstance().createRegistry(KEY);

	public static final Trigger ENTITY_TICK = new Trigger(ValueType.LIVING);
	public static final Trigger ENTITY_JOIN = new Trigger(ValueType.ENTITY);

	public static void register(BiConsumer<ResourceLocation, Trigger> registry) {
		registry.accept(Constants.id("entity_tick"), ENTITY_TICK);
		registry.accept(Constants.id("entity_join"), ENTITY_JOIN);
	}

	private Triggers() {
	}
}
