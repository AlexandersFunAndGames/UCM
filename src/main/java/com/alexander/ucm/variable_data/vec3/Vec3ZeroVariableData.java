package com.alexander.ucm.variable_data.vec3;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

public class Vec3ZeroVariableData extends VariableData {

	public static Vec3ZeroVariableData load(CompoundTag tag) {
		return new Vec3ZeroVariableData();
	}
	
	@Override
	public Object get() {
		return Vec3.ZERO;
	}

	@Override
	public VariableData crystalise() {
		return new Vec3NewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.VEC3_ZERO.get();
	}

}