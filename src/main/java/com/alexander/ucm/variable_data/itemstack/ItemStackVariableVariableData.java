package com.alexander.ucm.variable_data.itemstack;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

public class ItemStackVariableVariableData extends VariableData {

	public VariableData item;
	public VariableData count;
	public VariableData nbt;
	
	public ItemStackVariableVariableData(VariableData item, VariableData count, VariableData nbt) {
		this.item = item;
		this.count = count;
		this.nbt = nbt;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Item", item.save());
		tag.put("Count", count.save());
		tag.put("NBT", nbt.save());
		return tag;
	}
	
	public static ItemStackVariableVariableData load(CompoundTag tag) {
		return new ItemStackVariableVariableData(VariableData.fromReg(tag.getCompound("Item")), VariableData.fromReg(tag.getCompound("Count")), VariableData.fromReg(tag.getCompound("NBT")));
	}

	@Override
	public Object get() {
		return new ItemStack(ForgeRegistries.ITEMS.getValue(ResourceLocation.parse(item.getFlex())), count.<Number>getFlex().intValue(), nbt.getFlex());
	}
	
	@Override
	public VariableData crystalise() {
		return new ItemStackNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.ITEM_STACK_VARIABLE.get();
	}

}