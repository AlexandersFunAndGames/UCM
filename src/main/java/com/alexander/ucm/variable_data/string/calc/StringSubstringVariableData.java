package com.alexander.ucm.variable_data.string.calc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.string.StringNewVariableData;

import net.minecraft.nbt.CompoundTag;

public class StringSubstringVariableData extends VariableData {

	public final VariableData string;
	public final VariableData indexA;
	public final VariableData indexB;
	
	public StringSubstringVariableData(VariableData string, VariableData indexA, VariableData indexB) {
		this.string = string;
		this.indexA = indexA;
		this.indexB = indexB;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("String", string.save());
		tag.put("IndexA", indexA.save());
		tag.put("IndexB", indexB.save());
		return tag;
	}
	
	public static StringSubstringVariableData load(CompoundTag tag) {
		return new StringSubstringVariableData(VariableData.fromReg(tag.getCompound("String")), VariableData.fromReg(tag.getCompound("IndexA")), VariableData.fromReg(tag.getCompound("IndexB")));
	}
	
	@Override
	public Object get() {
		return string.<String>getFlex().substring(indexA.<Number>getFlex().intValue(), indexB.<Number>getFlex().intValue());
	}

	@Override
	public VariableData crystalise() {
		return new StringNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.STRING_SUBSTRING.get();
	}

}
