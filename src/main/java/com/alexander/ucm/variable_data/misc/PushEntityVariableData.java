package com.alexander.ucm.variable_data.misc;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public class PushEntityVariableData extends VariableData {

	public final VariableData entity;
	public final VariableData motion;
	
	public PushEntityVariableData(VariableData entity, VariableData motion) {
		this.entity = entity;
		this.motion = motion;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		tag.put("Motion", motion.save());
		return tag;
	}
	
	public static PushEntityVariableData load(CompoundTag tag) {
		return new PushEntityVariableData(VariableData.fromReg(tag.getCompound("Entity")), VariableData.fromReg(tag.getCompound("Motion")));
	}
	
	
	@Override
	public Object get() {
		Vec3 vec3 = motion.getFlex();
		entity.<Entity>getFlex().push(vec3.x, vec3.y, vec3.z);
		return null;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.PUSH_ENTITY.get();
	}

}
