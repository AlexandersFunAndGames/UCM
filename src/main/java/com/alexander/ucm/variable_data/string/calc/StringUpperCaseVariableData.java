package com.alexander.ucm.variable_data.string.calc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.string.StringNewVariableData;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.registries.ForgeRegistries;

public class StringUpperCaseVariableData extends VariableData {

	public final VariableData string;
	
	public StringUpperCaseVariableData(VariableData string) {
		this.string = string;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("String", string.save());
		return tag;
	}
	
	public static StringUpperCaseVariableData load(CompoundTag tag) {
		return new StringUpperCaseVariableData(VariableData.fromReg(tag.getCompound("String")));
	}
	
	@Override
	public Object get() {
		return string.<String>getFlex().toUpperCase();
	}

	@Override
	public VariableData crystalise() {
		return new StringNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.STRING_UPPER_CASE.get();
	}

}
