package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;

public class NumLevelGameTimeVariableData extends VariableData {

	public final VariableData level;
	
	public NumLevelGameTimeVariableData(VariableData level) {
		this.level = level;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Level", level.save());
		return tag;
	}
	
	public static NumLevelGameTimeVariableData load(CompoundTag tag) {
		return new NumLevelGameTimeVariableData(VariableData.fromReg(tag.getCompound("Vec3")));
	}
	
	@Override
	public Object get() {
		return level.<Level>getFlex().getGameTime();
	}
	
	@Override
	public VariableData crystalise() {
		return new NumNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_LEVEL_GAME_TIME.get();
	}

}
