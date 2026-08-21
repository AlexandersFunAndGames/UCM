package com.alexander.ucm.variable_data.string;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.interfaces.HasStoredData;
import com.alexander.ucm.variable_data.StoredDataInstance;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

public class StringEntitySoundSourceVariableData extends VariableData {

	public final VariableData entity;
	
	public StringEntitySoundSourceVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static StringEntitySoundSourceVariableData load(CompoundTag tag) {
		return new StringEntitySoundSourceVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Entity>getFlex().getSoundSource().name();
	}
	
	@Override
	public void set(VariableData setTo) {
		String s = setTo.getFlex();	
		HasStoredData e = entity.<HasStoredData>getFlex();
		if (s == null) {
			e.removeStoredData("builtin_sound_source");
		} else {
			e.storeData("builtin_sound_source", new StoredDataInstance(new StringNewVariableData(s), 0, true));
		}
	}

	@Override
	public VariableData crystalise() {
		return new StringNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.STRING_ENTITY_SOUND_SOURCE.get();
	}

}
