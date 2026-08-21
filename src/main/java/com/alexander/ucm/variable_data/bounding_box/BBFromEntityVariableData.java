package com.alexander.ucm.variable_data.bounding_box;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

public class BBFromEntityVariableData extends VariableData {

	public final VariableData entity;
	
	public BBFromEntityVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static BBFromEntityVariableData load(CompoundTag tag) {
		return new BBFromEntityVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Entity>getFlex().getBoundingBox();
	}

	@Override
	public VariableData crystalise() {
		return new BBNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BB_FROM_ENTITY.get();
	}

}
