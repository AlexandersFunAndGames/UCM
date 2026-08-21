package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

public class NumLivingTimeUsingItemVariableData extends VariableData {

	public final VariableData entity;
	
	public NumLivingTimeUsingItemVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static NumLivingTimeUsingItemVariableData load(CompoundTag tag) {
		return new NumLivingTimeUsingItemVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return (float)entity.<LivingEntity>getFlex().getTicksUsingItem() / 20.0F;
	}

	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_LIVING_TIME_USING_ITEM.get();
	}

}
