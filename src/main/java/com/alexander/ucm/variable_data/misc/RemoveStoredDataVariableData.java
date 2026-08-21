package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.interfaces.HasStoredData;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class RemoveStoredDataVariableData extends VariableData {

	public final VariableData storing;
	public final VariableData storageKey;
	
	public RemoveStoredDataVariableData(VariableData storing, VariableData storageKey) {
		this.storing = storing;
		this.storageKey = storageKey;
	}

	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Storing", storing.save());
		tag.put("StorageKey", storageKey.save());
		return tag;
	}
	
	public static RemoveStoredDataVariableData load(CompoundTag tag) {
		return new RemoveStoredDataVariableData(VariableData.fromReg(tag.getCompound("Storing")), VariableData.fromReg(tag.getCompound("StorageKey")));
	}
	
	@Override
	public Object get() {
		storing.<HasStoredData>getFlex().removeStoredData(storageKey.getFlex());
		
		return null;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.REMOVE_STORED_DATA.get();
	}

}