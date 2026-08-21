package com.alexander.ucm.variable_data.entity;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

public class EntityRootVehicleVariableData extends VariableData {

	public final VariableData entity;
	
	public EntityRootVehicleVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static EntityRootVehicleVariableData load(CompoundTag tag) {
		return new EntityRootVehicleVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Entity>getFlex().getRootVehicle();
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.ENTITY_ROOT_VEHICLE.get();
	}

}
