package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class FromNBTVariableData extends VariableData {

	public final VariableData nbt;
	
	public FromNBTVariableData(VariableData nbt) {
		this.nbt = nbt;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("NBT", nbt.save());
		return tag;
	}
	
	public static FromNBTVariableData load(CompoundTag tag) {
		return new FromNBTVariableData(VariableData.fromReg(tag.getCompound("NBT")));
	}
	
	@Override
	public Object get() {
		return VariableData.fromReg(nbt.<CompoundTag>getFlex()).getFlex();
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.FROM_NBT.get();
	}

}