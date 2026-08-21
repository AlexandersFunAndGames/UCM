package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.UCM;
import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class NumRandomBetweenVariableData extends VariableData {

	public final VariableData min;
	public final VariableData max;
	
	public NumRandomBetweenVariableData(VariableData min, VariableData max) {
		this.min = min;
		this.max = max;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Min", min.save());
		tag.put("Max", max.save());
		return tag;
	}
	
	public static NumRandomBetweenVariableData load(CompoundTag tag) {
		return new NumRandomBetweenVariableData(VariableData.fromReg(tag.getCompound("Min")), VariableData.fromReg(tag.getCompound("Max")));
	}
	
	@Override
	public Object get() {
		float f = min.<Number>getFlex().floatValue();
		float f1 = max.<Number>getFlex().floatValue();
		return f + (UCM.RANDOM.nextFloat() * (f1 - f));
	}
	
	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_RANDOM_BETWEEN.get();
	}

}