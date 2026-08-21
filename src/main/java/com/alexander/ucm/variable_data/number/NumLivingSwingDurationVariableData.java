package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.interfaces.HasStoredData;
import com.alexander.ucm.variable_data.StoredDataInstance;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

public class NumLivingSwingDurationVariableData extends VariableData {

	public final VariableData entity;
	
	public NumLivingSwingDurationVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static NumLivingSwingDurationVariableData load(CompoundTag tag) {
		return new NumLivingSwingDurationVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return (float)entity.<LivingEntity>getFlex().getCurrentSwingDuration() / 20.0F;
	}
	
	@Override
	public void set(VariableData setTo) {
		Number n = setTo.getFlex();	
		HasStoredData e = entity.<HasStoredData>getFlex();
		if (n == null) {
			e.removeStoredData("builtin_swing_duration");
		} else {
			e.storeData("builtin_swing_duration", new StoredDataInstance(new NumNewVariableData(n.doubleValue()), 0, true));
		}
	}

	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_LIVING_SWING_DURATION.get();
	}

}
