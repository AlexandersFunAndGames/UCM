package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

public class BoolEntityHasHorizontalCollisionVariableData extends VariableData {

	public final VariableData entity;
	
	public BoolEntityHasHorizontalCollisionVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static BoolEntityHasHorizontalCollisionVariableData load(CompoundTag tag) {
		return new BoolEntityHasHorizontalCollisionVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Entity>getFlex().horizontalCollision;
	}

	@Override
	public void set(VariableData setTo) {
		Entity e = entity.<Entity>getFlex();
		e.horizontalCollision = setTo.getFlex();
	}

	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_ENTITY_HAS_HORIZONTAL_COLLISION.get();
	}

}
