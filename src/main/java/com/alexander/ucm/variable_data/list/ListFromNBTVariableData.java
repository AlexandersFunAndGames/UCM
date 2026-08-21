package com.alexander.ucm.variable_data.list;

import java.util.List;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.nbt.NBTNewVariableData;
import com.google.common.collect.Lists;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

public class ListFromNBTVariableData extends VariableData {

	public final VariableData nbt;
	public final VariableData name;
	
	public ListFromNBTVariableData(VariableData nbt, VariableData name) {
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
	
	public static ListFromNBTVariableData load(CompoundTag tag) {
		return new ListFromNBTVariableData(VariableData.fromReg(tag.getCompound("NBT")), VariableData.fromReg(tag.getCompound("Name")));
	}
	
	@Override
	public Object get() {
		List<VariableData> list = Lists.newArrayList();
		ListTag listTag = nbt.<CompoundTag>getFlex().getList(name.getFlex(), 10);
		for (int i = 0; i < listTag.size(); i++) {
			list.add(new NBTNewVariableData(listTag.getCompound(i)));
		}
		return list;
	}
	
	@Override
	public VariableData crystalise() {
		return new ListNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.LIST_FROM_NBT.get();
	}

}
