package com.alexander.ucm.variable_data.keyed_data;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.string.StringNewVariableData;

import net.minecraft.nbt.CompoundTag;

public class KeyedDataNewVariableData extends VariableData {

	public VariableData key;
	public VariableData data;
	
	public KeyedDataNewVariableData(VariableData key, VariableData data) {
		this.key = key;
		this.data = data;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Key", key.save());
		tag.put("Data", data.save());
		return tag;
	}
	
	public static KeyedDataNewVariableData load(CompoundTag tag) {
		return new KeyedDataNewVariableData(VariableData.fromReg(tag.getCompound("Key")), VariableData.fromReg(tag.getCompound("Data")));
	}

	@Override
	public Object get() {
		return new KeyedData(key.getFlex(), data);
	}
	
	@Override
	public VariableData crystalise() {
		KeyedData d = getFlex();
		return new KeyedDataNewVariableData(new StringNewVariableData(d.key()), d.data().crystalise());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.KEYED_DATA_NEW.get();
	}

}