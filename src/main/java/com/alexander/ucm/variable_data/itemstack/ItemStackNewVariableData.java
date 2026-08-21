package com.alexander.ucm.variable_data.itemstack;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

public class ItemStackNewVariableData extends VariableData {

	public ItemStack value;
	
	public ItemStackNewVariableData(ItemStack value) {
		this.value = value;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Value", value.save(new CompoundTag()));
		return tag;
	}
	
	public static ItemStackNewVariableData load(CompoundTag tag) {
		return new ItemStackNewVariableData(ItemStack.of(tag.getCompound("Value")));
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
		return this;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.ITEM_STACK_NEW.get();
	}

}