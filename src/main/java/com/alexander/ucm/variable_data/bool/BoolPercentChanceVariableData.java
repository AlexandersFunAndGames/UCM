package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.UCM;
import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;

public class BoolPercentChanceVariableData extends VariableData {

	public final VariableData chance;
	
	public BoolPercentChanceVariableData(VariableData chance) {
		this.chance = chance;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Chance", chance.save());
		return tag;
	}
	
	public static BoolPercentChanceVariableData load(CompoundTag tag) {
		return new BoolPercentChanceVariableData(VariableData.fromReg(tag.getCompound("Chance")));
	}
	
	@Override
	public Object get() {
		return (UCM.RANDOM.nextFloat() * 100.0F) <= chance.<Number>getFlex().doubleValue();
	}
	
	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_PERCENT_CHANCE.get();
	}

}
