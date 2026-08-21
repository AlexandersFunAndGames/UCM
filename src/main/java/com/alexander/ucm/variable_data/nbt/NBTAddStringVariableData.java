package com.alexander.ucm.variable_data.nbt;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class NBTAddStringVariableData extends VariableData {

	public final VariableData nbt;
	public final VariableData string;
	public final VariableData name;
	
	public NBTAddStringVariableData(VariableData nbt, VariableData string, VariableData name) {
		this.nbt = nbt;
		this.string = string;
		this.name = name;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("NBT", nbt.save());
		tag.put("String", string.save());
		tag.put("Name", name.save());
		return tag;
	}
	
	public static NBTAddStringVariableData load(CompoundTag tag) {
		return new NBTAddStringVariableData(VariableData.fromReg(tag.getCompound("NBT")), VariableData.fromReg(tag.getCompound("String")), VariableData.fromReg(tag.getCompound("Name")));
	}
	
	@Override
	public Object get() {
		CompoundTag tag = nbt.<CompoundTag>getFlex().getCompound(name.getFlex());
		tag.putString(name.getFlex(), string.getFlex());
		return tag;
	}
	
	@Override
	public VariableData crystalise() {
		return new NBTNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NBT_ADD_STRING.get();
	}

}
