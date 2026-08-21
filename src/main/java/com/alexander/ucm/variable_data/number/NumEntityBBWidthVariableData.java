package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.interfaces.HasStoredData;
import com.alexander.ucm.variable_data.StoredDataInstance;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

public class NumEntityBBWidthVariableData extends VariableData {

	public final VariableData entity;
	
	public NumEntityBBWidthVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static NumEntityBBWidthVariableData load(CompoundTag tag) {
		return new NumEntityBBWidthVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Entity>getFlex().getBbWidth();
	}
	
	@Override
	public void set(VariableData setTo) {
		Number n = setTo.getFlex();	
		HasStoredData e = entity.<HasStoredData>getFlex();
		if (n == null) {
			e.removeStoredData("builtin_bb_width");
		} else {
			e.storeData("builtin_bb_width", new StoredDataInstance(new NumNewVariableData(n.doubleValue()), 0, true));
		}
	}
	
	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_ENTITY_BB_WIDTH.get();
	}

}
