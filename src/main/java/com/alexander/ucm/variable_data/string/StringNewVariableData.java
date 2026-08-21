package com.alexander.ucm.variable_data.string;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class StringNewVariableData extends VariableData {

	public String value;
	
	public StringNewVariableData(String value) {
		this.value = value;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.putString("Value", value);
		return tag;
	}
	
	public static StringNewVariableData load(CompoundTag tag) {
		return new StringNewVariableData(tag.getString("Value"));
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
		return VariableDataTypeInit.STRING_NEW.get();
	}

}