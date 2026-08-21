package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

public class NumEntityDrownTimeVariableData extends VariableData {

	public final VariableData entity;
	
	public NumEntityDrownTimeVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static NumEntityDrownTimeVariableData load(CompoundTag tag) {
		return new NumEntityDrownTimeVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return (float)entity.<Entity>getFlex().getMaxAirSupply() / 20.0F;
	}

	@Override
	public void set(VariableData setTo) {
		entity.<Entity>getFlex().setAirSupply((int)(setTo.<Number>getFlex().floatValue() * 20.0F));
	}

	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_ENTITY_DROWN_TIME.get();
	}

}
