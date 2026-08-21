package com.alexander.ucm.variable_data.level;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

public class LevelFromEntityVariableData extends VariableData {

	public final VariableData entity;
	
	public LevelFromEntityVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static LevelFromEntityVariableData load(CompoundTag tag) {
		return new LevelFromEntityVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Entity>getFlex().level();
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.LEVEL_FROM_ENTITY.get();
	}

}
