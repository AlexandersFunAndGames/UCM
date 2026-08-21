package com.alexander.ucm.variable_data.itemstack;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

public class ItemStackFromNBTVariableData extends VariableData {

	public final VariableData nbt;
	
	public ItemStackFromNBTVariableData(VariableData nbt) {
		this.nbt = nbt;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("NBT", nbt.save());
		return tag;
	}
	
	public static ItemStackFromNBTVariableData load(CompoundTag tag) {
		return new ItemStackFromNBTVariableData(VariableData.fromReg(tag.getCompound("NBT")));
	}
	
	@Override
	public Object get() {
		return ItemStack.of(nbt.<CompoundTag>getFlex());
	}
	
	@Override
	public VariableData crystalise() {
		return new ItemStackNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.ITEM_STACK_FROM_NBT.get();
	}

}
