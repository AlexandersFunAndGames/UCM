package com.alexander.ucm.variable_data;

import java.util.function.Function;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;

import net.minecraft.nbt.CompoundTag;

public record VariableDataType<T extends VariableData>(Supplier<Codec<T>> codec, Function<CompoundTag, T> loadFunction) {

	public static <T extends VariableData> Supplier<VariableDataType<T>> create(Supplier<Codec<T>> codec, Function<CompoundTag, T> loadFunction) { 
		return () -> new VariableDataType<T>(codec, loadFunction);
	}
	
}
