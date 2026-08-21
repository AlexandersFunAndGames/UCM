package com.alexander.ucm.variable_data.string;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

public class StringItemTypeVariableData extends VariableData {

	public final VariableData itemStack;
	
	public StringItemTypeVariableData(VariableData itemStack) {
		this.itemStack = itemStack;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("ItemStack", itemStack.save());
		return tag;
	}
	
	public static StringItemTypeVariableData load(CompoundTag tag) {
		return new StringItemTypeVariableData(VariableData.fromReg(tag.getCompound("ItemStack")));
	}
	
	@Override
	public Object get() {
		return ForgeRegistries.ITEMS.getKey(itemStack.<ItemStack>getFlex().getItem()).toString();
	}

	@Override
	public VariableData crystalise() {
		return new StringNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.STRING_ITEM_TYPE.get();
	}

}
