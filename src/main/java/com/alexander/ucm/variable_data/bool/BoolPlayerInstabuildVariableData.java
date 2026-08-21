package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

public class BoolPlayerInstabuildVariableData extends VariableData {

	public final VariableData entity;
	
	public BoolPlayerInstabuildVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static BoolPlayerInstabuildVariableData load(CompoundTag tag) {
		return new BoolPlayerInstabuildVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Player>getFlex().getAbilities().instabuild;
	}
	
	@Override
	public void set(VariableData setTo) {
		entity.<Player>getFlex().getAbilities().instabuild = setTo.getFlex();
	}

	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_PLAYER_INSTABUILD.get();
	}

}
