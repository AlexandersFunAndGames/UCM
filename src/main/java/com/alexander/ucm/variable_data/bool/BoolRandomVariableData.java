package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.UCM;
import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class BoolRandomVariableData extends VariableData {
	
	public static BoolRandomVariableData load(CompoundTag tag) {
		return new BoolRandomVariableData();
	}
	
	@Override
	public Object get() {
		return UCM.RANDOM.nextBoolean();
	}
	
	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_RANDOM.get();
	}

}