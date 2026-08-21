package com.alexander.ucm.variable_data.bounding_box;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class BBRepositionedOnVariableData extends VariableData {

	public VariableData bb;
	public VariableData pos;
	
	public BBRepositionedOnVariableData(VariableData bb, VariableData pos) {
		this.bb = bb;
		this.pos = pos;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("BB", bb.save());
		tag.put("Pos", pos.save());
		return tag;
	}
	
	public static BBRepositionedOnVariableData load(CompoundTag tag) {
		return new BBRepositionedOnVariableData(VariableData.fromReg(tag.getCompound("BB")), VariableData.fromReg(tag.getCompound("Pos")));
	}

	@Override
	public Object get() {
		AABB aabb = bb.getFlex();
		return AABB.ofSize(pos.<Vec3>getFlex().add(0, (aabb.maxY - aabb.minY) / 2.0D, 0), aabb.maxX - aabb.minX, aabb.maxY - aabb.minY, aabb.maxZ - aabb.minZ);
	}
	
	@Override
	public VariableData crystalise() {
		return new BBNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BB_REPOSITIONED_ON.get();
	}

}