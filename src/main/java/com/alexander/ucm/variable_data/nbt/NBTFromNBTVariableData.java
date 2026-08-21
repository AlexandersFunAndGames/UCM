package com.alexander.ucm.variable_data.nbt;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class NBTFromNBTVariableData extends VariableData {

	public final VariableData nbt;
	public final VariableData name;
	
	public NBTFromNBTVariableData(VariableData nbt, VariableData name) {
		this.nbt = nbt;
		this.name = name;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("NBT", nbt.save());
		tag.put("Name", name.save());
		return tag;
	}
	
	public static NBTFromNBTVariableData load(CompoundTag tag) {
		return new NBTFromNBTVariableData(VariableData.fromReg(tag.getCompound("NBT")), VariableData.fromReg(tag.getCompound("Name")));
	}
	
	@Override
	public Object get() {
		return nbt.<CompoundTag>getFlex().getCompound(name.getFlex());
	}
	
	@Override
	public VariableData crystalise() {
		return new NBTNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NBT_FROM_NBT.get();
	}

}
