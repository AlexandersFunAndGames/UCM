package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

public class NumPlayerFoodExhaustionVariableData extends VariableData {

	public final VariableData entity;
	
	public NumPlayerFoodExhaustionVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static NumPlayerFoodExhaustionVariableData load(CompoundTag tag) {
		return new NumPlayerFoodExhaustionVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<Player>getFlex().getFoodData().getExhaustionLevel();
	}
	
	@Override
	public void set(VariableData setTo) {
		entity.<Player>getFlex().getFoodData().setExhaustion(setTo.<Number>getFlex().floatValue());
	}

	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_PLAYER_FOOD_SATURATION.get();
	}

}
