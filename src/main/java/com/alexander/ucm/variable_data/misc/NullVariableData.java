package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class NullVariableData extends VariableData {
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		return tag;
	}
	
	public static NullVariableData load(CompoundTag tag) {
		return new NullVariableData();
	}

	@Override
	public Object get() {
		return null;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NULL.get();
	}

}