package com.alexander.ucm.variable_data.vec3;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

public class Vec3EntityMotionVariableData extends VariableData {

	public final VariableData entity;
	
	public Vec3EntityMotionVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static Vec3EntityMotionVariableData load(CompoundTag tag) {
		return new Vec3EntityMotionVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Entity>getFlex().getDeltaMovement();
	}

	@Override
	public void set(VariableData setTo) {
		Entity e = entity.<Entity>getFlex();
		e.setDeltaMovement(setTo.getFlex());
		e.hurtMarked = true;
	}

	@Override
	public VariableData crystalise() {
		return new Vec3NewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.VEC3_ENTITY_MOTION.get();
	}

}
