package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

public class NumVec3ZVariableData extends VariableData {

	public final VariableData vec3;
	
	public NumVec3ZVariableData(VariableData vec3) {
		this.vec3 = vec3;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Vec3", vec3.save());
		return tag;
	}
	
	public static NumVec3ZVariableData load(CompoundTag tag) {
		return new NumVec3ZVariableData(VariableData.fromReg(tag.getCompound("Vec3")));
	}
	
	@Override
	public Object get() {
		return vec3.<Vec3>getFlex().z;
	}

	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_VEC3_Z.get();
	}

}
