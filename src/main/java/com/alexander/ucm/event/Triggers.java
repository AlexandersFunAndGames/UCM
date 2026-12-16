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
	public static final Trigger ENTITY_SPAWN = new Trigger(ValueType.LIVING);
	public static final Trigger DATA_SET = new Trigger(ValueType.ENTITY, "had_before");
	public static final Trigger DATA_REMOVED = new Trigger(ValueType.ENTITY, "expired");
	public static final Trigger WORLD_DATA_SET = new Trigger(ValueType.LEVEL, "had_before");
	public static final Trigger WORLD_DATA_REMOVED = new Trigger(ValueType.LEVEL, "expired");

	public static void register(BiConsumer<ResourceLocation, Trigger> registry) {
		registry.accept(Constants.id("entity_tick"), ENTITY_TICK);
		registry.accept(Constants.id("entity_join"), ENTITY_JOIN);
		registry.accept(Constants.id("entity_spawn"), ENTITY_SPAWN);
		registry.accept(Constants.id("data_set"), DATA_SET);
		registry.accept(Constants.id("data_removed"), DATA_REMOVED);
		registry.accept(Constants.id("world_data_set"), WORLD_DATA_SET);
		registry.accept(Constants.id("world_data_removed"), WORLD_DATA_REMOVED);
	}

	private Triggers() {
	}
}
