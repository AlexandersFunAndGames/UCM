package com.alexander.ucm.variable_data.list;

import java.util.List;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.keyed_data.KeyedData;
import com.google.common.collect.Lists;

import net.minecraft.nbt.CompoundTag;

public class ListRemoveIfVariableData extends VariableData {

	public final VariableData list;
	public final VariableData condition;
	public final VariableData elementKey;
	
	public ListRemoveIfVariableData(VariableData list, VariableData condition, VariableData elementKey) {
		this.list = list;
		this.condition = condition;
		this.elementKey = elementKey;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("List", list.save());
		tag.put("Condition", condition.save());
		tag.put("ElementKey", elementKey.save());
		return tag;
	}
	
	public static ListRemoveIfVariableData load(CompoundTag tag) {
		return new ListRemoveIfVariableData(VariableData.fromReg(tag.getCompound("List")), VariableData.fromReg(tag.getCompound("Condition")), VariableData.fromReg(tag.getCompound("ElementKey")));
	}
	
	@Override
	public Object get() {
		List<VariableData> l = Lists.newArrayList();
		l.addAll(list.<List<VariableData>>getFlex());
		l.removeIf((e) -> {
			return KeyedData.performTask(condition.getFlex(), new ListNewVariableData(List.of(
					KeyedData.variable(new KeyedData(elementKey.getFlex(), e))
			)));
		});
		return l;
	}
	
	@Override
	public VariableData crystalise() {
		return new ListNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.LIST_REMOVE_IF.get();
	}

}
