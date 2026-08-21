package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class NumFromNBTByteVariableData extends VariableData {

	public final VariableData nbt;
	public final VariableData name;
	
	public NumFromNBTByteVariableData(VariableData nbt, VariableData name) {
		this.nbt = nbt;
		this.name = name;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("NBT", nbt.save());
		tag.put("Name", name.save());
		return tag;
	}
	
	public static NumFromNBTByteVariableData load(CompoundTag tag) {
		return new NumFromNBTByteVariableData(VariableData.fromReg(tag.getCompound("NBT")), VariableData.fromReg(tag.getCompound("Name")));
	}
	
	@Override
	public Object get() {
		return nbt.<CompoundTag>getFlex().getByte(name.getFlex());
	}
	
	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_FROM_NBT_BYTE.get();
	}

}
