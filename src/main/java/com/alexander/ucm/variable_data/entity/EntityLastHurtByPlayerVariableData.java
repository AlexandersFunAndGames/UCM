package com.alexander.ucm.variable_data.entity;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

public class EntityLastHurtByPlayerVariableData extends VariableData {

	public final VariableData entity;
	
	public EntityLastHurtByPlayerVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static EntityLastHurtByPlayerVariableData load(CompoundTag tag) {
		return new EntityLastHurtByPlayerVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<LivingEntity>getFlex().lastHurtByPlayer;
	}
	
	@Override
	public void set(VariableData setTo) {
		entity.<LivingEntity>getFlex().setLastHurtByPlayer(setTo.getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.ENTITY_LAST_HURT_BY_PLAYER.get();
	}

}
