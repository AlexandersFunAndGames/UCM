package com.alexander.ucm.variable_data.entity;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

public class EntityControllingPassengerVariableData extends VariableData {

	public final VariableData entity;
	
	public EntityControllingPassengerVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static EntityControllingPassengerVariableData load(CompoundTag tag) {
		return new EntityControllingPassengerVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Entity>getFlex().getControllingPassenger();
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.ENTITY_CONTROLLING_PASSENGER.get();
	}

}
