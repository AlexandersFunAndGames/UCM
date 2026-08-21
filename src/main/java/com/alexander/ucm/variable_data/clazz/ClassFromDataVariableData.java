package com.alexander.ucm.variable_data.clazz;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class ClassFromDataVariableData extends VariableData {

	public final VariableData data;
	
	public ClassFromDataVariableData(VariableData data) {
		this.data = data;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Data", data.save());
		return tag;
	}
	
	public static ClassFromDataVariableData load(CompoundTag tag) {
		return new ClassFromDataVariableData(VariableData.fromReg(tag.getCompound("Data")));
	}

	@Override
	public Object get() {
		return data.getFlex().getClass();
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.CLASS_FROM_DATA.get();
	}

}