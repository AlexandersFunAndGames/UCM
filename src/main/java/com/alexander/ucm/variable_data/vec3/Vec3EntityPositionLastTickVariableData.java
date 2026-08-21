package com.alexander.ucm.variable_data.vec3;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public class Vec3EntityPositionLastTickVariableData extends VariableData {

	public final VariableData entity;
	
	public Vec3EntityPositionLastTickVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static Vec3EntityPositionLastTickVariableData load(CompoundTag tag) {
		return new Vec3EntityPositionLastTickVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		Entity e = entity.<Entity>getFlex();
		return new Vec3(e.xo, e.yo, e.zo);
	}

	@Override
	public void set(VariableData setTo) {
		Vec3 get = setTo.getFlex();
		Entity e = entity.<Entity>getFlex();
		e.xo = get.x;
		e.yo = get.y;
		e.zo = get.z;
	}

	@Override
	public VariableData crystalise() {
		return new Vec3NewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.VEC3_ENTITY_POSITION_LAST_TICK.get();
	}

}
