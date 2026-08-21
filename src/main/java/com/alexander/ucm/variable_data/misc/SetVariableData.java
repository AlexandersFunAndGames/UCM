package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class SetVariableData extends VariableData {

	public final VariableData data;
	public final VariableData setTo;
	
	public SetVariableData(VariableData data, VariableData setTo) {
		this.data = data;
		this.setTo = setTo;
	}

	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Data", data.save());
		tag.put("SetTo", setTo.save());
		return tag;
	}
	
	public static SetVariableData load(CompoundTag tag) {
		return new SetVariableData(VariableData.fromReg(tag.getCompound("Data")), VariableData.fromReg(tag.getCompound("SetTo")));
	}
	
	@Override
	public Object get() {
		data.set(setTo);
		
		return null;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.SET.get();
	}

}