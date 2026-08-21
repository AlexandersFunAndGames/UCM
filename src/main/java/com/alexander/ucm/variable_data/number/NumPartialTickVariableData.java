package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;

public class NumPartialTickVariableData extends VariableData {
	
	public static NumPartialTickVariableData load(CompoundTag tag) {
		return new NumPartialTickVariableData();
	}
	
	@Override
	public Object get() {
		return Minecraft.getInstance().getPartialTick();
	}

	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_PARTIAL_TICK.get();
	}

}
