package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.interfaces.HasStoredData;
import com.alexander.ucm.variable_data.StoredDataInstance;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

public class BoolEntityFireImmuneVariableData extends VariableData {

	public final VariableData entity;
	
	public BoolEntityFireImmuneVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static BoolEntityFireImmuneVariableData load(CompoundTag tag) {
		return new BoolEntityFireImmuneVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Entity>getFlex().fireImmune();
	}
	
	@Override
	public void set(VariableData setTo) {
		Boolean b = setTo.getFlex();	
		HasStoredData e = entity.<HasStoredData>getFlex();
		if (b == null) {
			e.removeStoredData("builtin_fire_immune");
		} else {
			e.storeData("builtin_fire_immune", new StoredDataInstance(new BoolNewVariableData(b.booleanValue()), 0, true));
		}
	}

	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_ENTITY_FIRE_IMMUNE.get();
	}

}
