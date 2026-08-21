package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;

public class BoolLevelIsThunderingVariableData extends VariableData {

	public final VariableData level;
	
	public BoolLevelIsThunderingVariableData(VariableData level) {
		this.level = level;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Level", level.save());
		return tag;
	}
	
	public static BoolLevelIsThunderingVariableData load(CompoundTag tag) {
		return new BoolLevelIsThunderingVariableData(VariableData.fromReg(tag.getCompound("Level")));
	}
	
	@Override
	public Object get() {
		return level.<Level>getFlex().isThundering();
	}

	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_LEVEL_IS_THUNDERING.get();
	}

}
