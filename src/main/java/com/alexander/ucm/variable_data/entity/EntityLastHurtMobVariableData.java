package com.alexander.ucm.variable_data.entity;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

public class EntityLastHurtMobVariableData extends VariableData {

	public final VariableData entity;
	
	public EntityLastHurtMobVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static EntityLastHurtMobVariableData load(CompoundTag tag) {
		return new EntityLastHurtMobVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<LivingEntity>getFlex().getLastHurtMob();
	}
	
	@Override
	public void set(VariableData setTo) {
		entity.<LivingEntity>getFlex().setLastHurtMob(setTo.getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.ENTITY_LAST_HURT_MOB.get();
	}

}
