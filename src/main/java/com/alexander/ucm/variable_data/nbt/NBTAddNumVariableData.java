package com.alexander.ucm.variable_data.nbt;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class NBTAddNumVariableData extends VariableData {

	public final VariableData nbt;
	public final VariableData num;
	public final VariableData name;
	
	public NBTAddNumVariableData(VariableData nbt, VariableData num, VariableData name) {
		this.nbt = nbt;
		this.num = num;
		this.name = name;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("NBT", nbt.save());
		tag.put("Num", num.save());
		tag.put("Name", name.save());
		return tag;
	}
	
	public static NBTAddNumVariableData load(CompoundTag tag) {
		return new NBTAddNumVariableData(VariableData.fromReg(tag.getCompound("NBT")), VariableData.fromReg(tag.getCompound("Num")), VariableData.fromReg(tag.getCompound("Name")));
	}
	
	@Override
	public Object get() {
		CompoundTag tag = nbt.<CompoundTag>getFlex().getCompound(name.getFlex());
		tag.putDouble(name.getFlex(), num.getFlex());
		return tag;
	}
	
	@Override
	public VariableData crystalise() {
		return new NBTNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NBT_ADD_NUM.get();
	}

}
