package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;

public class BoolGUIScreenOpenVariableData extends VariableData {
	
	public static BoolGUIScreenOpenVariableData load(CompoundTag tag) {
		return new BoolGUIScreenOpenVariableData();
	}
	
	@Override
	public Object get() {
		return Minecraft.getInstance().screen != null;
	}
	
	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_GUI_SCREEN_OPEN.get();
	}

}