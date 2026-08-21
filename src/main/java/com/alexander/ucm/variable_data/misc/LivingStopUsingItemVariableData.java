package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

public class LivingStopUsingItemVariableData extends VariableData {

	public final VariableData entity;
	
	public LivingStopUsingItemVariableData(VariableData entity) {
		this.entity = entity;
	}

	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static LivingStopUsingItemVariableData load(CompoundTag tag) {
		return new LivingStopUsingItemVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		entity.<LivingEntity>getFlex().stopUsingItem();
		
		return null;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.LIVING_STOP_USING_ITEM.get();
	}

}