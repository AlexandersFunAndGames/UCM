package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

public class NumEntityInvulTimeVariableData extends VariableData {

	public final VariableData entity;
	
	public NumEntityInvulTimeVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static NumEntityInvulTimeVariableData load(CompoundTag tag) {
		return new NumEntityInvulTimeVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Entity>getFlex().invulnerableTime;
	}

	@Override
	public void set(VariableData setTo) {
		Entity e = entity.<Entity>getFlex();
		e.invulnerableTime = setTo.<Number>getFlex().intValue();
	}

	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_ENTITY_INVUL_TIME.get();
	}

}
