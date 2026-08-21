package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.keyed_data.KeyedData;

import net.minecraft.nbt.CompoundTag;

public class RemoveKeyedDataVariableData extends VariableData {

	public final VariableData key;
	
	public RemoveKeyedDataVariableData(VariableData key) {
		this.key = key;
	}

	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Key", key.save());
		return tag;
	}
	
	public static RemoveKeyedDataVariableData load(CompoundTag tag) {
		return new RemoveKeyedDataVariableData(VariableData.fromReg(tag.getCompound("Key")));
	}
	
	@Override
	public Object get() {
		KeyedData.remove(key.getFlex());
		
		return null;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.REMOVE_KEYED_DATA.get();
	}

}