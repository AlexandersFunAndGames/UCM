package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

public class NumEntitySecondsOnFireVariableData extends VariableData {

	public final VariableData entity;
	
	public NumEntitySecondsOnFireVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static NumEntitySecondsOnFireVariableData load(CompoundTag tag) {
		return new NumEntitySecondsOnFireVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return (float)entity.<Entity>getFlex().getRemainingFireTicks() / 20.0F;
	}

	@Override
	public void set(VariableData setTo) {
		Entity e = entity.<Entity>getFlex();
		e.setRemainingFireTicks((int)(setTo.<Number>getFlex().floatValue() * 20.0F));
	}

	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_ENTITY_SECONDS_ON_FIRE.get();
	}

}
