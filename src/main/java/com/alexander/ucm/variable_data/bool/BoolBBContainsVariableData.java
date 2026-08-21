package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.AABB;

public class BoolBBContainsVariableData extends VariableData {

	public final VariableData bb;
	public final VariableData pos;
	
	public BoolBBContainsVariableData(VariableData bb, VariableData pos) {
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
	
	public static BoolBBContainsVariableData load(CompoundTag tag) {
		return new BoolBBContainsVariableData(VariableData.fromReg(tag.getCompound("BB")), VariableData.fromReg(tag.getCompound("Pos")));
	}
	
	@Override
	public Object get() {
		return bb.<AABB>getFlex().contains(pos.getFlex());
	}

	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_BB_CONTAINS.get();
	}

}
