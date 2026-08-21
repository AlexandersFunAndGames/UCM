package com.alexander.ucm.variable_data.nbt;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class NBTAddNBTVariableData extends VariableData {

	public final VariableData a;
	public final VariableData b;
	public final VariableData name;
	
	public NBTAddNBTVariableData(VariableData a, VariableData b, VariableData name) {
		this.a = a;
		this.b = b;
		this.name = name;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("A", a.save());
		tag.put("B", b.save());
		tag.put("Name", name.save());
		return tag;
	}
	
	public static NBTAddNBTVariableData load(CompoundTag tag) {
		return new NBTAddNBTVariableData(VariableData.fromReg(tag.getCompound("A")), VariableData.fromReg(tag.getCompound("B")), VariableData.fromReg(tag.getCompound("Name")));
	}
	
	@Override
	public Object get() {
		CompoundTag tag = a.<CompoundTag>getFlex().getCompound(name.getFlex());
		tag.put(name.getFlex(), b.getFlex());
		return tag;
	}
	
	@Override
	public VariableData crystalise() {
		return new NBTNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NBT_ADD_NBT.get();
	}

}
