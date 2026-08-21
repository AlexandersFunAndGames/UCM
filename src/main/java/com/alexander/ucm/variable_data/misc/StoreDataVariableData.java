package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.interfaces.HasStoredData;
import com.alexander.ucm.variable_data.StoredDataInstance;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class StoreDataVariableData extends VariableData {

	public final VariableData storeIn;
	public final VariableData data;
	public final VariableData storageKey;
	public final VariableData duration;
	public final VariableData save;
	public final VariableData crystalise;
	
	public StoreDataVariableData(VariableData storeIn, VariableData storageKey, VariableData data, VariableData duration, VariableData save, VariableData crystalise) {
		this.storeIn = storeIn;
		this.data = data;
		this.storageKey = storageKey;
		this.duration = duration;
		this.save = save;
		this.crystalise = crystalise;
	}

	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("StoreIn", storeIn.save());
		tag.put("Data", data.save());
		tag.put("StorageKey", storageKey.save());
		tag.put("Duration", duration.save());
		tag.put("Save", save.save());
		tag.put("Crystalise", crystalise.save());
		return tag;
	}
	
	public static StoreDataVariableData load(CompoundTag tag) {
		return new StoreDataVariableData(VariableData.fromReg(tag.getCompound("StoreIn")), VariableData.fromReg(tag.getCompound("StorageKey")), VariableData.fromReg(tag.getCompound("Data")), VariableData.fromReg(tag.getCompound("Duration")), VariableData.fromReg(tag.getCompound("Save")), VariableData.fromReg(tag.getCompound("Crystalise")));
	}
	
	@Override
	public Object get() {
		boolean shouldCrystalise = crystalise.<Boolean>getFlex();
		VariableData d = shouldCrystalise ? data.crystalise() : data;
		storeIn.<HasStoredData>getFlex().storeData(storageKey.getFlex(), new StoredDataInstance(d, (int)(duration.<Number>getFlex().doubleValue() * 20.0D), save.getFlex()));
		
		return shouldCrystalise ? d.getFlex() : false;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.STORE_DATA.get();
	}

}