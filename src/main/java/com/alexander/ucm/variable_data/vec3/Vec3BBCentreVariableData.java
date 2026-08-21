package com.alexander.ucm.variable_data.vec3;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.AABB;

public class Vec3BBCentreVariableData extends VariableData {

	public final VariableData bb;
	
	public Vec3BBCentreVariableData(VariableData bb) {
		this.bb = bb;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("BB", bb.save());
		return tag;
	}
	
	public static Vec3BBCentreVariableData load(CompoundTag tag) {
		return new Vec3BBCentreVariableData(VariableData.fromReg(tag.getCompound("BB")));
	}
	
	@Override
	public Object get() {
		return bb.<AABB>getFlex().getCenter();
	}

	@Override
	public VariableData crystalise() {
		return new Vec3NewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.VEC3_BB_CENTRE.get();
	}

}
