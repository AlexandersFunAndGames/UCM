package com.alexander.ucm.variable_data.nbt;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class NBTFromDataSaveVariableData extends VariableData {

	public final VariableData data;
	
	public NBTFromDataSaveVariableData(VariableData data) {
		this.data = data;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Data", data.save());
		return tag;
	}
	
	public static NBTFromDataSaveVariableData load(CompoundTag tag) {
		return new NBTFromDataSaveVariableData(VariableData.fromReg(tag.getCompound("Data")));
	}
	
	@Override
	public Object get() {
		return data.save();
	}
	
	@Override
	public VariableData crystalise() {
		return new NBTNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NBT_FROM_DATA_SAVE.get();
	}

}
