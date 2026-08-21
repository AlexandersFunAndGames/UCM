package com.alexander.ucm.variable_data.entity;

import java.util.UUID;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

public class EntityByUUIDVariableData extends VariableData {

	public final VariableData level;
	public final VariableData entityUUID;
	
	public EntityByUUIDVariableData(VariableData level, VariableData entityUUID) {
		this.level = level;
		this.entityUUID = entityUUID;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Level", level.save());
		tag.put("EntityUUID", entityUUID.save());
		return tag;
	}
	
	public static EntityByUUIDVariableData load(CompoundTag tag) {
		return new EntityByUUIDVariableData(VariableData.fromReg(tag.getCompound("Level")), VariableData.fromReg(tag.getCompound("EntityUUID")));
	}
	
	@Override
	public Object get() {
		return level.<ServerLevel>getFlex().getEntity(UUID.fromString(entityUUID.getFlex()));
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.ENTITY_BY_UUID.get();
	}

}
