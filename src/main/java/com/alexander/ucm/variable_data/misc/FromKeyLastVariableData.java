package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.keyed_data.KeyedData;

import net.minecraft.nbt.CompoundTag;

public class FromKeyLastVariableData extends VariableData {

	public final VariableData key;
	
	public FromKeyLastVariableData(VariableData key) {
		this.key = key;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Key", key.save());
		return tag;
	}
	
	public static FromKeyLastVariableData load(CompoundTag tag) {
		return new FromKeyLastVariableData(VariableData.fromReg(tag.getCompound("Key")));
	}
	
	@Override
	public Object get() {
		VariableData fromKey = KeyedData.getLast(key.getFlex());
		if (fromKey != null) {
			return fromKey.getFlex();
		}
		return null;
	}

	@Override
	public VariableData crystalise() {
		return KeyedData.getLast(key.getFlex()).crystalise();
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.FROM_KEY_LAST.get();
	}

}