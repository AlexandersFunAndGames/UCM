package com.alexander.ucm.variable_data.list;

import java.util.List;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.google.common.collect.Lists;

import net.minecraft.nbt.CompoundTag;

public class ListAddVariableData extends VariableData {

	public final VariableData list;
	public final VariableData element;
	
	public ListAddVariableData(VariableData list, VariableData element) {
		this.list = list;
		this.element = element;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("List", list.save());
		tag.put("Element", element.save());
		return tag;
	}
	
	public static ListAddVariableData load(CompoundTag tag) {
		return new ListAddVariableData(VariableData.fromReg(tag.getCompound("List")), VariableData.fromReg(tag.getCompound("Element")));
	}
	
	@Override
	public Object get() {
		List<VariableData> l = Lists.newArrayList();
		l.addAll(list.<List<VariableData>>getFlex());
		l.add(element);
		return l;
	}
	
	@Override
	public VariableData crystalise() {
		return new ListNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.LIST_ADD.get();
	}

}
