package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public class NumDistanceBetweenVariableData extends VariableData {

	public final VariableData a;
	public final VariableData b;
	
	public NumDistanceBetweenVariableData(VariableData a, VariableData b) {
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
	
	public static NumDistanceBetweenVariableData load(CompoundTag tag) {
		return new NumDistanceBetweenVariableData(VariableData.fromReg(tag.getCompound("A")), VariableData.fromReg(tag.getCompound("B")));
	}
	
	@Override
	public Object get() {
		Object oA = a.getFlex();
		Object oB = b.getFlex();
		Vec3 vA = oA instanceof Entity e ? e.position() : (Vec3)oA;
		Vec3 vB = oB instanceof Entity e ? e.position() : (Vec3)oB;
		float f = (float) (vA.x - vB.x);
		float f1 = (float) (vA.y - vB.y);
		float f2 = (float) (vA.z - vB.z);
		return Mth.sqrt(f * f + f1 * f1 + f2 * f2);
	}
	
	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_DISTANCE_BETWEEN.get();
	}

}
