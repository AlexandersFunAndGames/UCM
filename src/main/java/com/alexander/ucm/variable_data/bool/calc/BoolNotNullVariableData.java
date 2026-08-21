package com.alexander.ucm.variable_data.bool.calc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.bool.BoolNewVariableData;

import net.minecraft.nbt.CompoundTag;

public class BoolNotNullVariableData extends VariableData {

	public final VariableData checking;
	
	public BoolNotNullVariableData(VariableData checking) {
		this.checking = checking;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Checking", checking.save());
		return tag;
	}
	
	public static BoolNotNullVariableData load(CompoundTag tag) {
		return new BoolNotNullVariableData(VariableData.fromReg(tag.getCompound("Checking")));
	}
	
	@Override
	public Object get() {
		return (boolean)(checking != null && checking.getFlex() != null);
	}
	
	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_NOT_NULL.get();
	}

}
