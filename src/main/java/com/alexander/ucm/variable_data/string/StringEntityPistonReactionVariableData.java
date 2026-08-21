package com.alexander.ucm.variable_data.string;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.interfaces.HasStoredData;
import com.alexander.ucm.variable_data.StoredDataInstance;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.bool.BoolNewVariableData;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

public class StringEntityPistonReactionVariableData extends VariableData {

	public final VariableData entity;
	
	public StringEntityPistonReactionVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static StringEntityPistonReactionVariableData load(CompoundTag tag) {
		return new StringEntityPistonReactionVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Entity>getFlex().getPistonPushReaction().name();
	}
	
	@Override
	public void set(VariableData setTo) {
		String s = setTo.getFlex();	
		HasStoredData e = entity.<HasStoredData>getFlex();
		if (s == null) {
			e.removeStoredData("builtin_piston_reaction");
		} else {
			e.storeData("builtin_piston_reaction", new StoredDataInstance(new StringNewVariableData(s), 0, true));
		}
	}

	@Override
	public VariableData crystalise() {
		return new StringNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.STRING_ENTITY_PISTON_REACTION.get();
	}

}
