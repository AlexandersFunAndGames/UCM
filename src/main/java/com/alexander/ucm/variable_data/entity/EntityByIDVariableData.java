package com.alexander.ucm.variable_data.entity;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;

public class EntityByIDVariableData extends VariableData {

	public final VariableData level;
	public final VariableData entityId;
	
	public EntityByIDVariableData(VariableData level, VariableData entityId) {
		this.level = level;
		this.entityId = entityId;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Level", level.save());
		tag.put("EntityID", entityId.save());
		return tag;
	}
	
	public static EntityByIDVariableData load(CompoundTag tag) {
		return new EntityByIDVariableData(VariableData.fromReg(tag.getCompound("Level")), VariableData.fromReg(tag.getCompound("EntityID")));
	}
	
	@Override
	public Object get() {
		return level.<Level>getFlex().getEntity(entityId.<Number>getFlex().intValue());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.ENTITY_BY_ID.get();
	}

}
