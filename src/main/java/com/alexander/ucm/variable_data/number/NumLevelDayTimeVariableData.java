package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;

public class NumLevelDayTimeVariableData extends VariableData {

	public final VariableData level;
	
	public NumLevelDayTimeVariableData(VariableData level) {
		this.level = level;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Level", level.save());
		return tag;
	}
	
	public static NumLevelDayTimeVariableData load(CompoundTag tag) {
		return new NumLevelDayTimeVariableData(VariableData.fromReg(tag.getCompound("Vec3")));
	}
	
	@Override
	public Object get() {
		return level.<Level>getFlex().getDayTime();
	}
	
	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_LEVEL_DAY_TIME.get();
	}

}
