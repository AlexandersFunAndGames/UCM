package com.alexander.ucm.variable_data.list;

import java.util.List;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.google.common.collect.Lists;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

public class ListNewVariableData extends VariableData {

	public List<VariableData> value;
	
	public ListNewVariableData(List<VariableData> value) {
		this.value = value;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Value", new ListTag());
		value.forEach(v -> {
			CompoundTag t = new CompoundTag();
			t.put("Value", v.save());
			tag.getList("Value", 10).add(t);
		});
		return tag;
	}
	
	public static ListNewVariableData load(CompoundTag tag) {
		List<VariableData> value = Lists.newArrayList();
		for (int i = 0; i < tag.getList("Value", 10).size(); i++) {
			value.add(VariableData.fromReg(tag.getList("Value", 10).getCompound(i).getCompound("Value")));
		}
		return new ListNewVariableData(value);
	}

	@Override
	public Object get() {
		return value;
	}
	
	@Override
	public void set(VariableData setTo) {
		value = setTo.getFlex();
	}
	
	@Override
	public VariableData crystalise() {
		List<VariableData> list = Lists.newArrayList();
		value.forEach((v) -> {
			list.add(v.crystalise());
		});
		return new ListNewVariableData(list);
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.LIST_NEW.get();
	}

}