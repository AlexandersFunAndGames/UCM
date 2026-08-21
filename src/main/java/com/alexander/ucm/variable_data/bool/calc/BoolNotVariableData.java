package com.alexander.ucm.variable_data.bool.calc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.bool.BoolNewVariableData;

import net.minecraft.nbt.CompoundTag;

public class BoolNotVariableData extends VariableData {

	public final VariableData bool;
	
	public BoolNotVariableData(VariableData bool) {
		this.bool = bool;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Bool", bool.save());
		return tag;
	}
	
	public static BoolNotVariableData load(CompoundTag tag) {
		return new BoolNotVariableData(VariableData.fromReg(tag.getCompound("Bool")));
	}
	
	@Override
	public Object get() {
		return !bool.<Boolean>getFlex();
	}
	
	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_NOT.get();
	}

}
