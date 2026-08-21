package com.alexander.ucm.variable_data.bounding_box;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class BBAtVariableData extends VariableData {

	public VariableData size;
	public VariableData pos;	
	
	public BBAtVariableData(VariableData size, VariableData pos) {
		this.size = size;
		this.pos = pos;		
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Size", size.save());
		tag.put("Pos", pos.save());		
		return tag;
	}
	
	public static BBAtVariableData load(CompoundTag tag) {
		return new BBAtVariableData(VariableData.fromReg(tag.getCompound("Size")), VariableData.fromReg(tag.getCompound("Pos")));
	}

	@Override
	public Object get() {
		Vec3 vec3 = size.getFlex();
		return AABB.ofSize(pos.getFlex(), vec3.x, vec3.y, vec3.z);
	}
	
	@Override
	public VariableData crystalise() {
		return new BBNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BB_AT.get();
	}

}