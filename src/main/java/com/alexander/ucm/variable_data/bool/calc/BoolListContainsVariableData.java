package com.alexander.ucm.variable_data.bool.calc;

import java.util.List;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.bool.BoolNewVariableData;

import net.minecraft.nbt.CompoundTag;

public class BoolListContainsVariableData extends VariableData {

	public final VariableData list;
	public final VariableData data;
	
	public BoolListContainsVariableData(VariableData list, VariableData data) {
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
	
	public static BoolListContainsVariableData load(CompoundTag tag) {
		return new BoolListContainsVariableData(VariableData.fromReg(tag.getCompound("List")), VariableData.fromReg(tag.getCompound("Data")));
	}
	
	@Override
	public Object get() {
		return list.<List<VariableData>>getFlex().contains(data);
	}
	
	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_LIST_CONTAINS.get();
	}

}
