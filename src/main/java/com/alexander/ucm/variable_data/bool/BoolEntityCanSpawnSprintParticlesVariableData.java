package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.interfaces.HasStoredData;
import com.alexander.ucm.variable_data.StoredDataInstance;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

public class BoolEntityCanSpawnSprintParticlesVariableData extends VariableData {

	public final VariableData entity;
	
	public BoolEntityCanSpawnSprintParticlesVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static BoolEntityCanSpawnSprintParticlesVariableData load(CompoundTag tag) {
		return new BoolEntityCanSpawnSprintParticlesVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Entity>getFlex().canSpawnSprintParticle();
	}
	
	@Override
	public void set(VariableData setTo) {
		Boolean b = setTo.getFlex();	
		HasStoredData e = entity.<HasStoredData>getFlex();
		if (b == null) {
			e.removeStoredData("builtin_can_spawn_sprint_particles");
		} else {
			e.storeData("builtin_can_spawn_sprint_particles", new StoredDataInstance(new BoolNewVariableData(b.booleanValue()), 0, true));
		}
	}

	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_ENTITY_CAN_SPAWN_SPRINT_PARTICLES.get();
	}

}
