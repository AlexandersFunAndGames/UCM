package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

public class NumFirstIndexOfStringVariableData extends VariableData {

	public final VariableData a;
	public final VariableData b;
	
	public NumFirstIndexOfStringVariableData(VariableData a, VariableData b) {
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
	
	public static NumFirstIndexOfStringVariableData load(CompoundTag tag) {
		return new NumFirstIndexOfStringVariableData(VariableData.fromReg(tag.getCompound("A")), VariableData.fromReg(tag.getCompound("B")));
	}
	
	@Override
	public Object get() {
		return a.<String>getFlex().indexOf(b.<String>getFlex());
	}
	
	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_FIRST_INDEX_OF_STRING.get();
	}

}
