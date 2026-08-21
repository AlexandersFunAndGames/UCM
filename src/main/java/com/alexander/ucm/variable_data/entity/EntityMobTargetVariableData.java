package com.alexander.ucm.variable_data.entity;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Mob;

public class EntityMobTargetVariableData extends VariableData {

	public final VariableData entity;
	
	public EntityMobTargetVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static EntityMobTargetVariableData load(CompoundTag tag) {
		return new EntityMobTargetVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Mob>getFlex().getTarget();
	}
	
	@Override
	public void set(VariableData setTo) {
		entity.<Mob>getFlex().setTarget(setTo.getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.ENTITY_MOB_TARGET.get();
	}

}
