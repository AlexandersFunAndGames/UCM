package com.alexander.ucm.variable_data.bounding_box;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.vec3.Vec3NewVariableData;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class BBNewVariableData extends VariableData {

	public VariableData min;
	public VariableData max;
	
	public BBNewVariableData(VariableData min, VariableData max) {
		this.min = min;
		this.max = max;
	}
	
	public BBNewVariableData(AABB aabb) {
		this.min = new Vec3NewVariableData(new Vec3(aabb.minX, aabb.minY, aabb.minZ));
		this.max = new Vec3NewVariableData(new Vec3(aabb.maxX, aabb.maxY, aabb.maxZ));
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Min", min.save());
		tag.put("Max", max.save());
		return tag;
	}
	
	public static BBNewVariableData load(CompoundTag tag) {
		return new BBNewVariableData(VariableData.fromReg(tag.getCompound("Min")), VariableData.fromReg(tag.getCompound("Max")));
	}

	@Override
	public Object get() {
		Vec3 a = min.getFlex();
		Vec3 b = max.getFlex();
		return new AABB(a.x, a.y, a.z, b.x, b.y, b.z);
	}
	
	@Override
	public void set(VariableData setTo) {
		AABB aabb = setTo.getFlex();
		this.min = new Vec3NewVariableData(new Vec3(aabb.minX, aabb.minY, aabb.minZ));
		this.max = new Vec3NewVariableData(new Vec3(aabb.maxX, aabb.maxY, aabb.maxZ));
	}
	
	@Override
	public VariableData crystalise() {
		return this;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BB_NEW.get();
	}

}