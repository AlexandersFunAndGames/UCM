package com.alexander.ucm.variable_data.number.calc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.number.NumNewVariableData;

import net.minecraft.nbt.CompoundTag;

public class NumRoundVariableData extends VariableData {

	public final VariableData a;
	public final VariableData b;
	
	public NumRoundVariableData(VariableData a, VariableData b) {
		this.a = a;
		this.b = b;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("A", a.save());
		tag.put("B", b.save());
		return tag;
	}
	
	public static NumRoundVariableData load(CompoundTag tag) {
		return new NumRoundVariableData(VariableData.fromReg(tag.getCompound("A")), VariableData.fromReg(tag.getCompound("B")));
	}
	
	@Override
	public Object get() {
		double aVal = a.<Number>getFlex().doubleValue();
		double bVal = b.<Number>getFlex().doubleValue();
		double temp = aVal % bVal;
	    if (temp < 0) 
	        temp = bVal + temp;
	    if (temp == 0) 
	        return aVal;
	    return aVal + bVal - temp;
	}
	
	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_ROUND.get();
	}

}
