package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.interfaces.HasStoredData;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class BoolHasStoredDataVariableData extends VariableData {

	public final VariableData target;
	public final VariableData storageKey;
	
	public BoolHasStoredDataVariableData(VariableData target, VariableData storageKey) {
		this.target = target;
		this.storageKey = storageKey;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Target", target.save());
		tag.put("StorageKey", storageKey.save());
		return tag;
	}
	
	public static BoolHasStoredDataVariableData load(CompoundTag tag) {
		return new BoolHasStoredDataVariableData(VariableData.fromReg(tag.getCompound("Target")), VariableData.fromReg(tag.getCompound("StorageKey")));
	}
	
	@Override
	public Object get() {
		return target.<HasStoredData>getFlex().hasStoredData(storageKey.getFlex());
	}
	
	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_HAS_STORED_DATA.get();
	}

}
