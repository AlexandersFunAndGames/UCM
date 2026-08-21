package com.alexander.ucm.variable_data.misc;

import java.util.List;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class FromListVariableData extends VariableData {

	public final VariableData list;
	public final VariableData index;
	
	public FromListVariableData(VariableData list, VariableData index) {
		this.list = list;
		this.index = index;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("List", list.save());
		tag.put("Index", index.save());
		return tag;
	}
	
	public static FromListVariableData load(CompoundTag tag) {
		return new FromListVariableData(VariableData.fromReg(tag.getCompound("List")), VariableData.fromReg(tag.getCompound("Index")));
	}
	
	@Override
	public Object get() {
		return list.<List<VariableData>>getFlex().get(index.<Number>getFlex().intValue()).getFlex();
	}
	
	@Override
	public VariableData crystalise() {
		return list.<List<VariableData>>getFlex().get(index.<Number>getFlex().intValue()).crystalise();
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.FROM_LIST.get();
	}

}