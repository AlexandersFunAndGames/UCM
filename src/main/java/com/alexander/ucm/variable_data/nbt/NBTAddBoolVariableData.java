package com.alexander.ucm.variable_data.nbt;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class NBTAddBoolVariableData extends VariableData {

	public final VariableData nbt;
	public final VariableData bool;
	public final VariableData name;
	
	public NBTAddBoolVariableData(VariableData nbt, VariableData bool, VariableData name) {
		this.nbt = nbt;
		this.bool = bool;
		this.name = name;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("NBT", nbt.save());
		tag.put("Bool", bool.save());
		tag.put("Name", name.save());
		return tag;
	}
	
	public static NBTAddBoolVariableData load(CompoundTag tag) {
		return new NBTAddBoolVariableData(VariableData.fromReg(tag.getCompound("NBT")), VariableData.fromReg(tag.getCompound("Bool")), VariableData.fromReg(tag.getCompound("Name")));
	}
	
	@Override
	public Object get() {
		CompoundTag tag = nbt.<CompoundTag>getFlex().getCompound(name.getFlex());
		tag.putBoolean(name.getFlex(), bool.getFlex());
		return tag;
	}
	
	@Override
	public VariableData crystalise() {
		return new NBTNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NBT_ADD_BOOL.get();
	}

}
