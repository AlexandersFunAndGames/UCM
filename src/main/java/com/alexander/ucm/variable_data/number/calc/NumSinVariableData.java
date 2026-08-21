package com.alexander.ucm.variable_data.number.calc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.number.NumNewVariableData;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

public class NumSinVariableData extends VariableData {

	public final VariableData num;
	
	public NumSinVariableData(VariableData num) {
		this.num = num;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Num", num.save());
		return tag;
	}
	
	public static NumSinVariableData load(CompoundTag tag) {
		return new NumSinVariableData(VariableData.fromReg(tag.getCompound("Num")));
	}
	
	@Override
	public Object get() {
		return Math.sin(num.<Number>getFlex().doubleValue());
	}
	
	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_SIN.get();
	}

}
