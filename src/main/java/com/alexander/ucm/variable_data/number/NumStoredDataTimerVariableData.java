package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.interfaces.HasStoredData;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class NumStoredDataTimerVariableData extends VariableData {

	public final VariableData storing;
	public final VariableData storageKey;
	
	public NumStoredDataTimerVariableData(VariableData storing, VariableData storageKey) {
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
	
	public static NumStoredDataTimerVariableData load(CompoundTag tag) {
		return new NumStoredDataTimerVariableData(VariableData.fromReg(tag.getCompound("Storing")), VariableData.fromReg(tag.getCompound("StorageKey")));
	}
	
	@Override
	public Object get() {
		return storing.<HasStoredData>getFlex().getStoredDataTimer(storageKey.getFlex());
	}
	
	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_STORED_DATA_TIMER.get();
	}

}