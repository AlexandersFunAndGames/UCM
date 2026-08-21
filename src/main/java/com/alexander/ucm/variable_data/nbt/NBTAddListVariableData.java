package com.alexander.ucm.variable_data.nbt;

import java.util.List;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

public class NBTAddListVariableData extends VariableData {

	public final VariableData nbt;
	public final VariableData list;
	public final VariableData name;
	
	public NBTAddListVariableData(VariableData nbt, VariableData list, VariableData name) {
		this.nbt = nbt;
		this.list = list;
		this.name = name;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("NBT", nbt.save());
		tag.put("List", list.save());
		tag.put("Name", name.save());
		return tag;
	}
	
	public static NBTAddListVariableData load(CompoundTag tag) {
		return new NBTAddListVariableData(VariableData.fromReg(tag.getCompound("NBT")), VariableData.fromReg(tag.getCompound("List")), VariableData.fromReg(tag.getCompound("Name")));
	}
	
	@Override
	public Object get() {
		CompoundTag tag = nbt.<CompoundTag>getFlex().getCompound(name.getFlex());
		String s = name.getFlex();
		tag.put(s, new ListTag());
		list.<List<VariableData>>getFlex().forEach(d -> {
			tag.getList("Value", 10).add(d.<CompoundTag>getFlex());
		});
		return tag;
	}
	
	@Override
	public VariableData crystalise() {
		return new NBTNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NBT_ADD_LIST.get();
	}

}
