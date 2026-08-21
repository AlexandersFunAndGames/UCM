package com.alexander.ucm.variable_data.number.calc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.number.NumNewVariableData;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

public class NumLerpVariableData extends VariableData {

	public final VariableData lerp;
	public final VariableData a;
	public final VariableData b;
	
	public NumLerpVariableData(VariableData lerp, VariableData a, VariableData b) {
		this.lerp = lerp;
		this.a = a;
		this.b = b;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Lerp", lerp.save());
		tag.put("A", a.save());
		tag.put("B", b.save());
		return tag;
	}
	
	public static NumLerpVariableData load(CompoundTag tag) {
		return new NumLerpVariableData(VariableData.fromReg(tag.getCompound("Lerp")), VariableData.fromReg(tag.getCompound("A")), VariableData.fromReg(tag.getCompound("B")));
	}
	
	@Override
	public Object get() {
		return Mth.lerp(lerp.<Number>getFlex().doubleValue(), a.<Number>getFlex().doubleValue(), b.<Number>getFlex().doubleValue());
	}
	
	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_LERP.get();
	}

}
