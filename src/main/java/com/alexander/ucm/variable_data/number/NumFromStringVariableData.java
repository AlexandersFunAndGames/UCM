package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class NumFromStringVariableData extends VariableData {

	public final VariableData string;
	
	public NumFromStringVariableData(VariableData string) {
		this.string = string;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("String", string.save());
		return tag;
	}
	
	public static NumFromStringVariableData load(CompoundTag tag) {
		return new NumFromStringVariableData(VariableData.fromReg(tag.getCompound("String")));
	}
	
	@Override
	public Object get() {
		return Double.parseDouble(string.<String>getFlex());
	}
	
	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_FROM_STRING.get();
	}

}