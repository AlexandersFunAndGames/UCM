package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;

public class BoolButtonPressedVariableData extends VariableData {

	public final VariableData button;
	
	public BoolButtonPressedVariableData(VariableData button) {
		this.button = button;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Button", button.save());
		return tag;
	}
	
	public static BoolButtonPressedVariableData load(CompoundTag tag) {
		return new BoolButtonPressedVariableData(VariableData.fromReg(tag.getCompound("Button")));
	}
	
	@Override
	public Object get() {
		return InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), button.<Double>getFlex().intValue());
	}
	
	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_BUTTON_PRESSED.get();
	}

}