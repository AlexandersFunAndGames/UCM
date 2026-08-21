package com.alexander.ucm.variable_data.vec3;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class Vec3BBMinVariableData extends VariableData {

	public final VariableData bb;
	
	public Vec3BBMinVariableData(VariableData bb) {
		this.bb = bb;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("BB", bb.save());
		return tag;
	}
	
	public static Vec3BBMinVariableData load(CompoundTag tag) {
		return new Vec3BBMinVariableData(VariableData.fromReg(tag.getCompound("BB")));
	}
	
	@Override
	public Object get() {
		AABB aabb = bb.getFlex();
		return new Vec3(aabb.minX, aabb.minY, aabb.minZ);
	}

	@Override
	public VariableData crystalise() {
		return new Vec3NewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.VEC3_BB_MIN.get();
	}

}
