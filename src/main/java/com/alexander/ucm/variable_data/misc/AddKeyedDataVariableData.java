package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.keyed_data.KeyedData;

import net.minecraft.nbt.CompoundTag;

public class AddKeyedDataVariableData extends VariableData {

	public final VariableData key;
	public final VariableData data;
	public final VariableData crystalise;
	
	public AddKeyedDataVariableData(VariableData key, VariableData data, VariableData crystalise) {
		this.key = key;
		this.data = data;
		this.crystalise = crystalise;
	}	

	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Key", key.save());
		tag.put("Data", data.save());
		tag.put("Crystalise", crystalise.save());
		return tag;
	}
	
	public static AddKeyedDataVariableData load(CompoundTag tag) {
		return new AddKeyedDataVariableData(VariableData.fromReg(tag.getCompound("Key")), VariableData.fromReg(tag.getCompound("Data")), VariableData.fromReg(tag.getCompound("Crystalise")));
	}
	
	@Override
	public Object get() {
		boolean shouldCrystalise = crystalise.<Boolean>getFlex();
		VariableData d = shouldCrystalise ? data.crystalise() : data;
		KeyedData.add(new KeyedData(key.getFlex(), d));
		
		return shouldCrystalise ? d.getFlex() : false;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.ADD_KEYED_DATA.get();
	}

}