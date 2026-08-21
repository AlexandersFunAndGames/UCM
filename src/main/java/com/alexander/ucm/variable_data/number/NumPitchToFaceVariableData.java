package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public class NumPitchToFaceVariableData extends VariableData {

	public final VariableData a;
	public final VariableData b;
	
	public NumPitchToFaceVariableData(VariableData a, VariableData b) {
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
	
	public static NumPitchToFaceVariableData load(CompoundTag tag) {
		return new NumPitchToFaceVariableData(VariableData.fromReg(tag.getCompound("A")), VariableData.fromReg(tag.getCompound("B")));
	}
	
	@Override
	public Object get() {
		Vec3 aVec = a.getFlex();
		Vec3 bVec = b.getFlex();
		double x = bVec.x - aVec.x;
		double y = bVec.y - aVec.y;
		double z = bVec.z - aVec.z;
		double distance = Math.sqrt(x * x + z * z);
		return (float) (-(Mth.atan2(y, distance) * (double) (180F / (float) Math.PI)));
	}
	
	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_PITCH_TO_FACE.get();
	}

}