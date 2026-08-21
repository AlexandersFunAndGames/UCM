package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class BoolLevelIsLoadedAtVariableData extends VariableData {

	public final VariableData level;
	public final VariableData pos;
	
	public BoolLevelIsLoadedAtVariableData(VariableData level, VariableData pos) {
		this.level = level;
		this.pos = pos;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Level", level.save());
		tag.put("Pos", pos.save());
		return tag;
	}
	
	public static BoolLevelIsLoadedAtVariableData load(CompoundTag tag) {
		return new BoolLevelIsLoadedAtVariableData(VariableData.fromReg(tag.getCompound("Level")), VariableData.fromReg(tag.getCompound("Pos")));
	}
	
	@Override
	public Object get() {
		return level.<Level>getFlex().isLoaded(BlockPos.containing(pos.<Vec3>getFlex()));
	}

	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_LEVEL_IS_LOADED_AT.get();
	}

}
