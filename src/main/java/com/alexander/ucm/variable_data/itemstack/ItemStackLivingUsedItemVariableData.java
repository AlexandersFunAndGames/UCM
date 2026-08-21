package com.alexander.ucm.variable_data.itemstack;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

public class ItemStackLivingUsedItemVariableData extends VariableData {

	public VariableData entity;
	
	public ItemStackLivingUsedItemVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static ItemStackLivingUsedItemVariableData load(CompoundTag tag) {
		return new ItemStackLivingUsedItemVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}

	@Override
	public Object get() {
		return entity.<LivingEntity>getFlex().getUseItem();
	}
	
	@Override
	public VariableData crystalise() {
		return new ItemStackNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.ITEM_STACK_LIVING_USED_ITEM.get();
	}

}