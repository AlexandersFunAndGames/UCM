package com.alexander.ucm.variable_data.list;

import java.util.List;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.google.common.collect.Lists;

import net.minecraft.nbt.CompoundTag;

public class ListAddAllVariableData extends VariableData {

	public final VariableData a;
	public final VariableData b;
	
	public ListAddAllVariableData(VariableData a, VariableData b) {
		this.a = a;
		this.b = b;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("A", a.save());
		tag.put("B", b.save());
		return tag;
	}
	
	public static ListAddAllVariableData load(CompoundTag tag) {
		return new ListAddAllVariableData(VariableData.fromReg(tag.getCompound("A")), VariableData.fromReg(tag.getCompound("B")));
	}
	
	@Override
	public Object get() {
		List<VariableData> l = Lists.newArrayList();
		l.addAll(a.<List<VariableData>>getFlex());
		l.addAll(b.<List<VariableData>>getFlex());
		return l;
	}
	
	@Override
	public VariableData crystalise() {
		return new ListNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.LIST_ADD_ALL.get();
	}

}
