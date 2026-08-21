package com.alexander.ucm.variable_data.vec3;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.number.NumNewVariableData;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

public class Vec3NewVariableData extends VariableData {

	public VariableData x;
	public VariableData y;
	public VariableData z;
	
	public Vec3NewVariableData(VariableData x, VariableData y, VariableData z) {
		this.x = x;
		this.y = y;
		this.z = z;
	}
	
	public Vec3NewVariableData(Vec3 vec3) {
		this.x = new NumNewVariableData(vec3.x);
		this.y = new NumNewVariableData(vec3.y);
		this.z = new NumNewVariableData(vec3.z);
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("X", x.save());
		tag.put("Y", y.save());
		tag.put("Z", z.save());
		return tag;
	}
	
	public static Vec3NewVariableData load(CompoundTag tag) {
		return new Vec3NewVariableData(VariableData.fromReg(tag.getCompound("X")), VariableData.fromReg(tag.getCompound("Y")), VariableData.fromReg(tag.getCompound("Z")));
	}

	@Override
	public Object get() {
		return new Vec3(x.getFlex(), y.getFlex(), z.getFlex());
	}
	
	@Override
	public void set(VariableData setTo) {
		Vec3 vec3 = setTo.<Vec3>getFlex();
		x = new NumNewVariableData(vec3.x);
		y = new NumNewVariableData(vec3.y);
		z = new NumNewVariableData(vec3.z);
	}
	
	@Override
	public VariableData crystalise() {
		return new Vec3NewVariableData(x.crystalise(), y.crystalise(), z.crystalise());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.VEC3_NEW.get();
	}

}