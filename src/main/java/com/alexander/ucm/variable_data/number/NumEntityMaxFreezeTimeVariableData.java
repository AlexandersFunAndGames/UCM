package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.interfaces.HasStoredData;
import com.alexander.ucm.variable_data.StoredDataInstance;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

public class NumEntityMaxFreezeTimeVariableData extends VariableData {

	public final VariableData entity;
	
	public NumEntityMaxFreezeTimeVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static NumEntityMaxFreezeTimeVariableData load(CompoundTag tag) {
		return new NumEntityMaxFreezeTimeVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return (float)entity.<Entity>getFlex().getTicksRequiredToFreeze() / 20.0F;
	}
	
	@Override
	public void set(VariableData setTo) {
		Number n = setTo.getFlex();	
		HasStoredData e = entity.<HasStoredData>getFlex();
		if (n == null) {
			e.removeStoredData("builtin_max_freeze_time");
		} else {
			e.storeData("builtin_max_freeze_time", new StoredDataInstance(new NumNewVariableData(n.doubleValue()), 0, true));
		}
	}

	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_ENTITY_MAX_FREEZE_TIME.get();
	}

}
