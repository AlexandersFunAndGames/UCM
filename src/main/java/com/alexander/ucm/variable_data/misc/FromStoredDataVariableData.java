package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.interfaces.HasStoredData;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class FromStoredDataVariableData extends VariableData {

	public final VariableData storing;
	public final VariableData storageKey;
	
	public FromStoredDataVariableData(VariableData storing, VariableData storageKey) {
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
	
	public static FromStoredDataVariableData load(CompoundTag tag) {
		return new FromStoredDataVariableData(VariableData.fromReg(tag.getCompound("Storing")), VariableData.fromReg(tag.getCompound("StorageKey")));
	}
	
	@Override
	public Object get() {
		System.out.print("\r\n" + storageKey.getFlex());
		return storing.<HasStoredData>getFlex().getStoredData(storageKey.getFlex()).getFlex();
	}
	
	@Override
	public VariableData crystalise() {
		return storing.<HasStoredData>getFlex().getStoredData(storageKey.getFlex()).crystalise();
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.FROM_STORED_DATA.get();
	}

}