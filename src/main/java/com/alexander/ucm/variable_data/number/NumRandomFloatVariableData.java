package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.UCM;
import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class NumRandomFloatVariableData extends VariableData {
	
	public final VariableData multiplier;
	
	public NumRandomFloatVariableData(VariableData multiplier) {
		this.multiplier = multiplier;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Multiplier", multiplier.save());
		return tag;
	}
	
	public static NumRandomFloatVariableData load(CompoundTag tag) {
		return new NumRandomFloatVariableData(VariableData.fromReg(tag.getCompound("Multiplier")));
	}
	
	@Override
	public Object get() {
		return UCM.RANDOM.nextFloat() * multiplier.<Number>getFlex().doubleValue();
	}
	
	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_RANDOM_FLOAT.get();
	}

}