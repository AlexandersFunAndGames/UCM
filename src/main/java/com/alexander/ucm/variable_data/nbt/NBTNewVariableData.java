package com.alexander.ucm.variable_data.nbt;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class NBTNewVariableData extends VariableData {

	public CompoundTag value;
	
	public NBTNewVariableData(CompoundTag value) {
		this.value = value;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Value", value);
		return tag;
	}
	
	public static NBTNewVariableData load(CompoundTag tag) {
		return new NBTNewVariableData(tag.getCompound("Value"));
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
		return VariableDataTypeInit.NBT_NEW.get();
	}

}