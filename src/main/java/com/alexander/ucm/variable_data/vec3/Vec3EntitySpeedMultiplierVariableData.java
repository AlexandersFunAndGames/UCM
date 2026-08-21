package com.alexander.ucm.variable_data.vec3;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

public class Vec3EntitySpeedMultiplierVariableData extends VariableData {

	public final VariableData entity;
	
	public Vec3EntitySpeedMultiplierVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static Vec3EntitySpeedMultiplierVariableData load(CompoundTag tag) {
		return new Vec3EntitySpeedMultiplierVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Entity>getFlex().stuckSpeedMultiplier;
	}

	@Override
	public void set(VariableData setTo) {
		Entity e = entity.<Entity>getFlex();
		e.stuckSpeedMultiplier = setTo.getFlex();
	}

	@Override
	public VariableData crystalise() {
		return new Vec3NewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.VEC3_ENTITY_SPEED_MULTIPLIER.get();
	}

}
