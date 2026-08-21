package com.alexander.ucm.variable_data.bool.calc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.bool.BoolNewVariableData;

import net.minecraft.nbt.CompoundTag;

public class BoolMoreOrEqualVariableData extends VariableData {

	public final VariableData a;
	public final VariableData b;
	
	public BoolMoreOrEqualVariableData(VariableData a, VariableData b) {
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
	
	public static BoolMoreOrEqualVariableData load(CompoundTag tag) {
		return new BoolMoreOrEqualVariableData(VariableData.fromReg(tag.getCompound("A")), VariableData.fromReg(tag.getCompound("B")));
	}
	
	@Override
	public Object get() {
		return a.<Number>getFlex().doubleValue() >= b.<Number>getFlex().doubleValue();
	}
	
	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_MORE_OR_EQUAL.get();
	}

}
