package com.alexander.ucm.variable_data.clazz;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class ClassByNameVariableData extends VariableData {

	public final VariableData name;
	
	public ClassByNameVariableData(VariableData name) {
		this.name = name;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Name", name.save());
		return tag;
	}
	
	public static ClassByNameVariableData load(CompoundTag tag) {
		return new ClassByNameVariableData(VariableData.fromReg(tag.getCompound("Name")));
	}

	@Override
	public Object get() {
		try {
			return Class.forName(name.getFlex());
		} catch (ClassNotFoundException e) {
			e.printStackTrace();
		}
		return null;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.CLASS_BY_NAME.get();
	}

}