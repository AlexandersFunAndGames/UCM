package com.alexander.ucm.variable_data.number.calc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.number.NumNewVariableData;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

public class NumClampVariableData extends VariableData {

	public final VariableData num;
	public final VariableData min;
	public final VariableData max;
	
	public NumClampVariableData(VariableData num, VariableData min, VariableData max) {
		this.num = num;
		this.min = min;
		this.max = max;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Num", num.save());
		tag.put("Min", min.save());
		tag.put("Max", max.save());
		return tag;
	}
	
	public static NumClampVariableData load(CompoundTag tag) {
		return new NumClampVariableData(VariableData.fromReg(tag.getCompound("Num")), VariableData.fromReg(tag.getCompound("Min")), VariableData.fromReg(tag.getCompound("Max")));
	}
	
	@Override
	public Object get() {
		return Mth.clamp(num.<Number>getFlex().doubleValue(), min.<Number>getFlex().doubleValue(), max.<Number>getFlex().doubleValue());
	}
	
	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_CLAMP.get();
	}

}
