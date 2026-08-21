package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Mob;

public class BoolMobPersistentVariableData extends VariableData {

	public final VariableData entity;
	
	public BoolMobPersistentVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static BoolMobPersistentVariableData load(CompoundTag tag) {
		return new BoolMobPersistentVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Mob>getFlex().isPersistenceRequired();
	}
	
	@Override
	public void set(VariableData setTo) {
		entity.<Mob>getFlex().persistenceRequired = setTo.getFlex();
	}

	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_MOB_PERSISTENT.get();
	}

}
