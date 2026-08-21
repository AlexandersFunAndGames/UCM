package com.alexander.ucm.variable_data.vec3;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

public class Vec3MultiplyVariableData extends VariableData {

	public final VariableData a;
	public final VariableData b;
	
	public Vec3MultiplyVariableData(VariableData a, VariableData b) {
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

	public static Vec3MultiplyVariableData load(CompoundTag tag) {
		return new Vec3MultiplyVariableData(VariableData.fromReg(tag.getCompound("A")), VariableData.fromReg(tag.getCompound("B")));
	}
	
	@Override
	public Object get() {
		Vec3 aFlex = a.getFlex();
		Object bFlex = b.getFlex();
		if (bFlex instanceof Vec3 vec3) {
			return aFlex.multiply(vec3);
		} else {
			Double d = ((Number)bFlex).doubleValue();
			return aFlex.multiply(d, d, d);
		}
	}

	@Override
	public VariableData crystalise() {
		return new Vec3NewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.VEC3_MULTIPLY.get();
	}

}