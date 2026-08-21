package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public class NumLivingBodyYawLastTickVariableData extends VariableData {

	public final VariableData entity;
	
	public NumLivingBodyYawLastTickVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static NumLivingBodyYawLastTickVariableData load(CompoundTag tag) {
		return new NumLivingBodyYawLastTickVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<LivingEntity>getFlex().yBodyRotO;
	}

	@Override
	public void set(VariableData setTo) {
		LivingEntity e = entity.<LivingEntity>getFlex();
		e.yBodyRotO = setTo.<Number>getFlex().floatValue();
	}

	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_LIVING_BODY_YAW_LAST_TICK.get();
	}

}
