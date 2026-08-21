package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

public class NumItemStackCountVariableData extends VariableData {

	public final VariableData itemStack;
	
	public NumItemStackCountVariableData(VariableData itemStack) {
		this.itemStack = itemStack;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("ItemStack", itemStack.save());
		return tag;
	}
	
	public static NumItemStackCountVariableData load(CompoundTag tag) {
		return new NumItemStackCountVariableData(VariableData.fromReg(tag.getCompound("ItemStack")));
	}
	
	@Override
	public Object get() {
		return itemStack.<ItemStack>getFlex().getCount();
	}
	
	@Override
	public void set(VariableData setTo) {
		itemStack.<ItemStack>getFlex().setCount(setTo.<Number>getFlex().intValue());
	}
	
	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_ITEM_STACK_COUNT.get();
	}

}
