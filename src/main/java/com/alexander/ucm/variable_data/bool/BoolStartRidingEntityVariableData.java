package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

public class BoolStartRidingEntityVariableData extends VariableData {

	public final VariableData vehicle;
	public final VariableData passenger;
	
	public BoolStartRidingEntityVariableData(VariableData vehicle, VariableData passenger) {
		this.vehicle = vehicle;
		this.passenger = passenger;
	}

	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Vehicle", vehicle.save());
		tag.put("Passenger", passenger.save());
		return tag;
	}
	
	public static BoolStartRidingEntityVariableData load(CompoundTag tag) {
		return new BoolStartRidingEntityVariableData(VariableData.fromReg(tag.getCompound("Vehicle")), VariableData.fromReg(tag.getCompound("Passenger")));
	}
	
	@Override
	public Object get() {
		return passenger.<Entity>getFlex().startRiding(vehicle.getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_START_RIDING_ENTITY.get();
	}

}