package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

public class NumLivingDeathTimeVariableData extends VariableData {

	public final VariableData entity;
	
	public NumLivingDeathTimeVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static NumLivingDeathTimeVariableData load(CompoundTag tag) {
		return new NumLivingDeathTimeVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return (float)entity.<LivingEntity>getFlex().deathTime / 20.0F;
	}

	@Override
	public void set(VariableData setTo) {
		LivingEntity e = entity.<LivingEntity>getFlex();
		e.deathTime = (int)(setTo.<Number>getFlex().floatValue() * 20.0F);
	}

	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_LIVING_DEATH_TIME.get();
	}

}
