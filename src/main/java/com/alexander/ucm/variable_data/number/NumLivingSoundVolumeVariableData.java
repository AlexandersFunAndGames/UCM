package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.interfaces.HasStoredData;
import com.alexander.ucm.variable_data.StoredDataInstance;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public class NumLivingSoundVolumeVariableData extends VariableData {

	public final VariableData entity;
	
	public NumLivingSoundVolumeVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static NumLivingSoundVolumeVariableData load(CompoundTag tag) {
		return new NumLivingSoundVolumeVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<LivingEntity>getFlex().getSoundVolume();
	}
	
	@Override
	public void set(VariableData setTo) {
		Number n = setTo.getFlex();	
		HasStoredData e = entity.<HasStoredData>getFlex();
		if (n == null) {
			e.removeStoredData("builtin_sound_volume");
		} else {
			e.storeData("builtin_sound_volume", new StoredDataInstance(new NumNewVariableData(n.doubleValue()), 0, true));
		}
	}

	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_LIVING_SOUND_VOLUME.get();
	}

}
