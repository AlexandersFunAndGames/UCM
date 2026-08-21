package com.alexander.ucm.variable_data.vec3;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

public class Vec3LerpVariableData extends VariableData {

	public final VariableData a;
	public final VariableData b;
	public final VariableData lerp;
	
	public Vec3LerpVariableData(VariableData a, VariableData b, VariableData lerp) {
		this.a = a;
		this.b = b;
		this.lerp = lerp;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("A", a.save());
		tag.put("B", b.save());
		tag.put("Lerp", lerp.save());
		return tag;
	}

	public static Vec3LerpVariableData load(CompoundTag tag) {
		return new Vec3LerpVariableData(VariableData.fromReg(tag.getCompound("A")), VariableData.fromReg(tag.getCompound("B")), VariableData.fromReg(tag.getCompound("Lerp")));
	}
	
	@Override
	public Object get() {
		return a.<Vec3>getFlex().lerp(b.getFlex(), lerp.<Number>getFlex().doubleValue());
	}

	@Override
	public VariableData crystalise() {
		return new Vec3NewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.VEC3_LERP.get();
	}

}