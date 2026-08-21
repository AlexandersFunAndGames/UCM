package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public class NumYawToFaceVariableData extends VariableData {

	public final VariableData a;
	public final VariableData b;
	
	public NumYawToFaceVariableData(VariableData a, VariableData b) {
		this.a = a;
		this.b = b;
	}

	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("A", a.save());
		tag.put("B", b.save());
		return tag;
	}
	
	public static NumYawToFaceVariableData load(CompoundTag tag) {
		return new NumYawToFaceVariableData(VariableData.fromReg(tag.getCompound("A")), VariableData.fromReg(tag.getCompound("B")));
	}
	
	@Override
	public Object get() {
		Vec3 aVec = a.getFlex();
		Vec3 bVec = b.getFlex();
		double x = bVec.x - aVec.x;
		double y = bVec.y - aVec.y;
		double z = bVec.z - aVec.z;
		return (float) (Mth.atan2(z, x) * (double) (180F / (float) Math.PI)) - 90.0F;
	}
	
	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_YAW_TO_FACE.get();
	}

}