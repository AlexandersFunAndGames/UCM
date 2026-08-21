package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Mob;

public class BoolMobAggressiveVariableData extends VariableData {

	public final VariableData entity;
	
	public BoolMobAggressiveVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static BoolMobAggressiveVariableData load(CompoundTag tag) {
		return new BoolMobAggressiveVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Mob>getFlex().isAggressive();
	}
	
	@Override
	public void set(VariableData setTo) {
		entity.<Mob>getFlex().setAggressive(setTo.getFlex());
	}

	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_MOB_AGGRESSIVE.get();
	}

}
