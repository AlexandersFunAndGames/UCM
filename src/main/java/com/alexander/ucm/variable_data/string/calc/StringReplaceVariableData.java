package com.alexander.ucm.variable_data.string.calc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.string.StringNewVariableData;

import net.minecraft.nbt.CompoundTag;

public class StringReplaceVariableData extends VariableData {

	public final VariableData string;
	public final VariableData a;
	public final VariableData b;
	
	public StringReplaceVariableData(VariableData string, VariableData a, VariableData b) {
		this.string = string;
		this.a = a;
		this.b = b;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("String", string.save());
		tag.put("A", a.save());
		tag.put("B", b.save());
		return tag;
	}
	
	public static StringReplaceVariableData load(CompoundTag tag) {
		return new StringReplaceVariableData(VariableData.fromReg(tag.getCompound("String")), VariableData.fromReg(tag.getCompound("A")), VariableData.fromReg(tag.getCompound("B")));
	}
	
	@Override
	public Object get() {
		return string.<String>getFlex().replaceAll(a.<String>getFlex(), b.<String>getFlex());
	}

	@Override
	public VariableData crystalise() {
		return new StringNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.STRING_REPLACE.get();
	}

}
