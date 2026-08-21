package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

public class NumPlayerTotalXPVariableData extends VariableData {

	public final VariableData entity;
	
	public NumPlayerTotalXPVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static NumPlayerTotalXPVariableData load(CompoundTag tag) {
		return new NumPlayerTotalXPVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Player>getFlex().totalExperience;
	}
	
	@Override
	public void set(VariableData setTo) {
		Player p = entity.<Player>getFlex();
		p.giveExperiencePoints(setTo.<Number>getFlex().intValue() - p.totalExperience);
	}

	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_PLAYER_TOTAL_XP.get();
	}

}
