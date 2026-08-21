package com.alexander.ucm.variable_data.string;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.registries.ForgeRegistries;

public class StringClassNameVariableData extends VariableData {

	public final VariableData clazz;
	
	public StringClassNameVariableData(VariableData clazz) {
		this.clazz = clazz;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Clazz", clazz.save());
		return tag;
	}
	
	public static StringClassNameVariableData load(CompoundTag tag) {
		return new StringClassNameVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return clazz.<Class<?>>getFlex().getName();
	}

	@Override
	public VariableData crystalise() {
		return new StringNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.STRING_CLASS_NAME.get();
	}

}
