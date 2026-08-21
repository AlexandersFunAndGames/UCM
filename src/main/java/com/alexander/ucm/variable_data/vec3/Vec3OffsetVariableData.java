package com.alexander.ucm.variable_data.vec3;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

public class Vec3OffsetVariableData extends VariableData {

	public final VariableData a;
	public final VariableData b;
	public final VariableData pitch;
	public final VariableData yaw;
	
	public Vec3OffsetVariableData(VariableData a, VariableData b, VariableData pitch, VariableData yaw) {
		this.a = a;
		this.b = b;
		this.pitch = pitch;
		this.yaw = yaw;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("A", a.save());
		tag.put("B", b.save());
		tag.put("Pitch", pitch.save());
		tag.put("Yaw", yaw.save());
		return tag;
	}

	public static Vec3OffsetVariableData load(CompoundTag tag) {
		return new Vec3OffsetVariableData(VariableData.fromReg(tag.getCompound("A")), VariableData.fromReg(tag.getCompound("B")), VariableData.fromReg(tag.getCompound("Pitch")), VariableData.fromReg(tag.getCompound("Yaw")));
	}
	
	@Override
	public Object get() {
		Vec3 v = b.<Vec3>getFlex()
				.zRot((float) Math.toRadians(pitch.<Number>getFlex().doubleValue()))
				.yRot((float) Math.toRadians(-yaw.<Number>getFlex().doubleValue()));
		return a.<Vec3>getFlex().add(v);
	}

	@Override
	public VariableData crystalise() {
		return new Vec3NewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.VEC3_OFFSET.get();
	}

}