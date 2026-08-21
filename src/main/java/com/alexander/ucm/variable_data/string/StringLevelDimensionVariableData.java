package com.alexander.ucm.variable_data.string;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;

public class StringLevelDimensionVariableData extends VariableData {

	public final VariableData level;
	
	public StringLevelDimensionVariableData(VariableData level) {
		this.level = level;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Level", level.save());
		return tag;
	}
	
	public static StringLevelDimensionVariableData load(CompoundTag tag) {
		return new StringLevelDimensionVariableData(VariableData.fromReg(tag.getCompound("Level")));
	}
	
	@Override
	public Object get() {
		Level l = level.<Level>getFlex();
		return l.registryAccess().registryOrThrow(Registries.DIMENSION).getKey(l);
	}

	@Override
	public VariableData crystalise() {
		return new StringNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.STRING_LEVEL_DIMENSION.get();
	}

}
