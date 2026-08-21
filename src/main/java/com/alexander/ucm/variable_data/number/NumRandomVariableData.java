package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.UCM;
import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class NumRandomVariableData extends VariableData {

	public final VariableData max;
	
	public NumRandomVariableData(VariableData max) {
		this.max = max;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Max", max.save());
		return tag;
	}
	
	public static NumRandomVariableData load(CompoundTag tag) {
		return new NumRandomVariableData(VariableData.fromReg(tag.getCompound("Max")));
	}
	
	@Override
	public Object get() {
		return UCM.RANDOM.nextInt(max.<Number>getFlex().intValue());
	}
	
	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_RANDOM.get();
	}

}