package com.alexander.ucm.variable_data.string;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class StringFromNBTVariableData extends VariableData {

	public final VariableData nbt;
	public final VariableData name;
	
	public StringFromNBTVariableData(VariableData nbt, VariableData name) {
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
	
	public static StringFromNBTVariableData load(CompoundTag tag) {
		return new StringFromNBTVariableData(VariableData.fromReg(tag.getCompound("NBT")), VariableData.fromReg(tag.getCompound("Name")));
	}
	
	@Override
	public Object get() {
		return nbt.<CompoundTag>getFlex().getString(name.getFlex());
	}
	
	@Override
	public VariableData crystalise() {
		return new StringNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.STRING_FROM_NBT.get();
	}

}
