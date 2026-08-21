package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public class NumLivingBodyYawVariableData extends VariableData {

	public final VariableData entity;
	
	public NumLivingBodyYawVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static NumLivingBodyYawVariableData load(CompoundTag tag) {
		return new NumLivingBodyYawVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<LivingEntity>getFlex().yBodyRot;
	}

	@Override
	public void set(VariableData setTo) {
		Entity e = entity.<Entity>getFlex();
		e.setYBodyRot(setTo.<Number>getFlex().floatValue());
	}

	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_LIVING_BODY_YAW.get();
	}

}
