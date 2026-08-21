package com.alexander.ucm.variable_data.string.calc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.string.StringNewVariableData;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.registries.ForgeRegistries;

public class StringLowerCaseVariableData extends VariableData {

	public final VariableData string;
	
	public StringLowerCaseVariableData(VariableData string) {
		this.string = string;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("String", string.save());
		return tag;
	}
	
	public static StringLowerCaseVariableData load(CompoundTag tag) {
		return new StringLowerCaseVariableData(VariableData.fromReg(tag.getCompound("String")));
	}
	
	@Override
	public Object get() {
		return string.<String>getFlex().toLowerCase();
	}

	@Override
	public VariableData crystalise() {
		return new StringNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.STRING_LOWER_CASE.get();
	}

}
