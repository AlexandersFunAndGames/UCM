package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

public class BoolLivingIsBabyVariableData extends VariableData {

	public final VariableData entity;
	
	public BoolLivingIsBabyVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static BoolLivingIsBabyVariableData load(CompoundTag tag) {
		return new BoolLivingIsBabyVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<LivingEntity>getFlex().isBaby();
	}
	
	@Override
	public void set(VariableData setTo) {
		entity.<Mob>getFlex().setBaby(setTo.getFlex());
	}

	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_LIVING_IS_BABY.get();
	}

}
