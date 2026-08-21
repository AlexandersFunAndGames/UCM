package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class NumFromNBTLongVariableData extends VariableData {

	public final VariableData nbt;
	public final VariableData name;
	
	public NumFromNBTLongVariableData(VariableData nbt, VariableData name) {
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
	
	public static NumFromNBTLongVariableData load(CompoundTag tag) {
		return new NumFromNBTLongVariableData(VariableData.fromReg(tag.getCompound("NBT")), VariableData.fromReg(tag.getCompound("Name")));
	}
	
	@Override
	public Object get() {
		return nbt.<CompoundTag>getFlex().getLong(name.getFlex());
	}
	
	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_FROM_NBT_LONG.get();
	}

}
