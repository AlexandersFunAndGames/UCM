package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

public class NumPlayerXPNeededForNextLevelVariableData extends VariableData {

	public final VariableData entity;
	
	public NumPlayerXPNeededForNextLevelVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static NumPlayerXPNeededForNextLevelVariableData load(CompoundTag tag) {
		return new NumPlayerXPNeededForNextLevelVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Player>getFlex().getXpNeededForNextLevel();
	}

	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_PLAYER_XP_NEEDED_FOR_NEXT_LEVEL.get();
	}

}
