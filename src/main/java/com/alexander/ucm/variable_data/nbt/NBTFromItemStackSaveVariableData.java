package com.alexander.ucm.variable_data.nbt;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

public class NBTFromItemStackSaveVariableData extends VariableData {

	public final VariableData itemStack;
	
	public NBTFromItemStackSaveVariableData(VariableData itemStack) {
		this.itemStack = itemStack;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("ItemStack", itemStack.save());
		return tag;
	}
	
	public static NBTFromItemStackSaveVariableData load(CompoundTag tag) {
		return new NBTFromItemStackSaveVariableData(VariableData.fromReg(tag.getCompound("ItemStack")));
	}
	
	@Override
	public Object get() {
		return itemStack.<ItemStack>getFlex().save(new CompoundTag());
	}
	
	@Override
	public VariableData crystalise() {
		return new NBTNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NBT_FROM_ITEM_STACK_SAVE.get();
	}

}
