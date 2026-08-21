package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.interfaces.HasStoredData;
import com.alexander.ucm.variable_data.StoredDataInstance;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

public class NumEntityBBHeightVariableData extends VariableData {

	public final VariableData entity;
	
	public NumEntityBBHeightVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static NumEntityBBHeightVariableData load(CompoundTag tag) {
		return new NumEntityBBHeightVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Entity>getFlex().getBbHeight();
	}
	
	@Override
	public void set(VariableData setTo) {
		Number n = setTo.getFlex();	
		HasStoredData e = entity.<HasStoredData>getFlex();
		if (n == null) {
			e.removeStoredData("builtin_bb_height");
		} else {
			e.storeData("builtin_bb_height", new StoredDataInstance(new NumNewVariableData(n.doubleValue()), 0, true));
		}
	}

	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_ENTITY_BB_HEIGHT.get();
	}

}
