package com.alexander.ucm.variable_data.bounding_box;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class BBInflatedVariableData extends VariableData {

	public VariableData bb;
	public VariableData amount;
	
	public BBInflatedVariableData(VariableData bb, VariableData amount) {
		this.bb = bb;
		this.amount = amount;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("BB", bb.save());
		tag.put("Amount", amount.save());
		return tag;
	}
	
	public static BBInflatedVariableData load(CompoundTag tag) {
		return new BBInflatedVariableData(VariableData.fromReg(tag.getCompound("BB")), VariableData.fromReg(tag.getCompound("Amount")));
	}

	@Override
	public Object get() {
		Object a = amount.getFlex();
		Vec3 vec3 = a instanceof Vec3 v ? v : new Vec3(((Number)a).doubleValue(), ((Number)a).doubleValue(), ((Number)a).doubleValue());
		return bb.<AABB>getFlex().inflate(vec3.x, vec3.y, vec3.z);
	}
	
	@Override
	public VariableData crystalise() {
		return new BBNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BB_INFLATED.get();
	}

}