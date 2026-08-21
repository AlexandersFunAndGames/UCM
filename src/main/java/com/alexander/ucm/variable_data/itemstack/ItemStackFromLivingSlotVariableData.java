package com.alexander.ucm.variable_data.itemstack;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

public class ItemStackFromLivingSlotVariableData extends VariableData {

	public VariableData entity;
	public VariableData slot;
	
	public ItemStackFromLivingSlotVariableData(VariableData entity, VariableData slot) {
		this.entity = entity;
		this.slot = slot;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		tag.put("Slot", slot.save());
		return tag;
	}
	
	public static ItemStackFromLivingSlotVariableData load(CompoundTag tag) {
		return new ItemStackFromLivingSlotVariableData(VariableData.fromReg(tag.getCompound("Entity")), VariableData.fromReg(tag.getCompound("Slot")));
	}

	@Override
	public Object get() {
		return entity.<LivingEntity>getFlex().getItemBySlot(Enum.valueOf(EquipmentSlot.class, slot.getFlex()));
	}
	
	@Override
	public void set(VariableData setTo) {
		entity.<LivingEntity>getFlex().setItemSlot(Enum.valueOf(EquipmentSlot.class, slot.getFlex()), setTo.getFlex());
	}
	
	@Override
	public VariableData crystalise() {
		return new ItemStackNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.ITEM_STACK_FROM_LIVING_SLOT.get();
	}

}