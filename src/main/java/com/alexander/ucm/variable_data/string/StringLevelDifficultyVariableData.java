package com.alexander.ucm.variable_data.string;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;

public class StringLevelDifficultyVariableData extends VariableData {

	public final VariableData level;
	
	public StringLevelDifficultyVariableData(VariableData level) {
		this.level = level;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Level", level.save());
		return tag;
	}
	
	public static StringLevelDifficultyVariableData load(CompoundTag tag) {
		return new StringLevelDifficultyVariableData(VariableData.fromReg(tag.getCompound("Level")));
	}
	
	@Override
	public Object get() {
		return level.<Level>getFlex().getDifficulty().name();
	}

	@Override
	public VariableData crystalise() {
		return new StringNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.STRING_LEVEL_DIFFICULTY.get();
	}

}
