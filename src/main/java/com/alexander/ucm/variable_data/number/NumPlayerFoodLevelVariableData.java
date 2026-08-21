package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

public class NumPlayerFoodLevelVariableData extends VariableData {

	public final VariableData entity;
	
	public NumPlayerFoodLevelVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static NumPlayerFoodLevelVariableData load(CompoundTag tag) {
		return new NumPlayerFoodLevelVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Player>getFlex().getFoodData().getFoodLevel();
	}
	
	@Override
	public void set(VariableData setTo) {
		entity.<Player>getFlex().getFoodData().setFoodLevel(setTo.<Number>getFlex().intValue());
	}

	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_PLAYER_FOOD_LEVEL.get();
	}

}
