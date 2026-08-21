package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class BoolNewVariableData extends VariableData {

	public boolean value;
	
	public BoolNewVariableData(boolean value) {
		this.value = value;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.putBoolean("Value", value);
		return tag;
	}
	
	public static BoolNewVariableData load(CompoundTag tag) {
		return new BoolNewVariableData(tag.getBoolean("Value"));
	}

	@Override
	public Object get() {
		return value;
	}
	
	@Override
	public void set(VariableData setTo) {
		value = setTo.getFlex();
	}
	
	@Override
	public VariableData crystalise() {
		return this;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_NEW.get();
	}

}