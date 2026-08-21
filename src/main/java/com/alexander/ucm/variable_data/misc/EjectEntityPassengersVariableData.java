package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

public class EjectEntityPassengersVariableData extends VariableData {

	public final VariableData entity;
	
	public EjectEntityPassengersVariableData(VariableData entity) {
		this.entity = entity;
	}

	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static EjectEntityPassengersVariableData load(CompoundTag tag) {
		return new EjectEntityPassengersVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		entity.<Entity>getFlex().ejectPassengers();
		
		return null;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.EJECT_ENTITY_PASSENGERS.get();
	}

}