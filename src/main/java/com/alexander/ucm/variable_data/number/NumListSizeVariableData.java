package com.alexander.ucm.variable_data.number;

import java.util.List;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class NumListSizeVariableData extends VariableData {

	public final VariableData list;
	
	public NumListSizeVariableData(VariableData list) {
		this.list = list;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("List", list.save());
		return tag;
	}
	
	public static NumListSizeVariableData load(CompoundTag tag) {
		return new NumListSizeVariableData(VariableData.fromReg(tag.getCompound("List")));
	}
	
	@Override
	public Object get() {
		return list.<List<VariableData>>getFlex().size();
	}
	
	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_LIST_SIZE.get();
	}

}