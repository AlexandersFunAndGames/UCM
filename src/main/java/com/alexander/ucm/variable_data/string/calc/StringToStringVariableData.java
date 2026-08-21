package com.alexander.ucm.variable_data.string.calc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.string.StringNewVariableData;

import net.minecraft.nbt.CompoundTag;

public class StringToStringVariableData extends VariableData {

	public VariableData data;
	
	public StringToStringVariableData(VariableData data) {
		this.data = data;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Data", data.save());
		return tag;
	}
	
	public static StringToStringVariableData load(CompoundTag tag) {
		return new StringToStringVariableData(VariableData.fromReg(tag.getCompound("Data")));
	}

	@Override
	public Object get() {
		return data.getFlex().toString();
	}
	
	@Override
	public VariableData crystalise() {
		return new StringNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.STRING_TO_STRING.get();
	}

}