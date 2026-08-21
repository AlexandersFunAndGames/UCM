package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.fml.ModList;

public class BoolModLoadedVariableData extends VariableData {

	public final VariableData modId;
	
	public BoolModLoadedVariableData(VariableData modId) {
		this.modId = modId;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("ModId", modId.save());
		return tag;
	}
	
	public static BoolModLoadedVariableData load(CompoundTag tag) {
		return new BoolModLoadedVariableData(VariableData.fromReg(tag.getCompound("ModId")));
	}
	
	@Override
	public Object get() {
		return ModList.get().isLoaded(modId.getFlex());
	}

	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_MOD_LOADED.get();
	}

}
