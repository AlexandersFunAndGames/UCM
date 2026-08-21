package com.alexander.ucm.variable_data.component;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

public class ComponentEntityCustomNameVariableData extends VariableData {

	public final VariableData entity;
	
	public ComponentEntityCustomNameVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static ComponentEntityCustomNameVariableData load(CompoundTag tag) {
		return new ComponentEntityCustomNameVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Entity>getFlex().getCustomName();
	}

	@Override
	public void set(VariableData setTo) {
		entity.<Entity>getFlex().setCustomName(setTo.getFlex());
	}
	
	@Override
	public VariableData crystalise() {
		return new ComponentNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.COMPONENT_ENTITY_CUSTOM_NAME.get();
	}

}
