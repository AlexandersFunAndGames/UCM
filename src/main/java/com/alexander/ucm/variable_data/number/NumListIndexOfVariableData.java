package com.alexander.ucm.variable_data.number;

import java.util.List;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class NumListIndexOfVariableData extends VariableData {

	public final VariableData list;
	public final VariableData data;
	
	public NumListIndexOfVariableData(VariableData list, VariableData data) {
		this.list = list;
		this.data = data;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("List", list.save());
		tag.put("Data", data.save());
		return tag;
	}
	
	public static NumListIndexOfVariableData load(CompoundTag tag) {
		return new NumListIndexOfVariableData(VariableData.fromReg(tag.getCompound("List")), VariableData.fromReg(tag.getCompound("Data")));
	}
	
	@Override
	public Object get() {
		return list.<List<VariableData>>getFlex().indexOf(data);
	}
	
	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_LIST_INDEX_OF.get();
	}

}