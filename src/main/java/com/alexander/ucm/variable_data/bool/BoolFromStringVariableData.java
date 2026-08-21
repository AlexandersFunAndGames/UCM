package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class BoolFromStringVariableData extends VariableData {

	public final VariableData string;
	
	public BoolFromStringVariableData(VariableData string) {
		this.string = string;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("String", string.save());
		return tag;
	}
	
	public static BoolFromStringVariableData load(CompoundTag tag) {
		return new BoolFromStringVariableData(VariableData.fromReg(tag.getCompound("String")));
	}
	
	@Override
	public Object get() {
		return Boolean.parseBoolean(string.<String>getFlex());
	}
	
	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_FROM_STRING.get();
	}

}