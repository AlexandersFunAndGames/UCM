package com.alexander.ucm.variable_data.component;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

public class ComponentFromStringDecodedVariableData extends VariableData {

	public final VariableData string;
	
	public ComponentFromStringDecodedVariableData(VariableData string) {
		this.string = string;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("String", string.save());
		return tag;
	}
	
	public static ComponentFromStringDecodedVariableData load(CompoundTag tag) {
		return new ComponentFromStringDecodedVariableData(VariableData.fromReg(tag.getCompound("String")));
	}
	
	@Override
	public Object get() {
		return Component.Serializer.fromJson(string.<String>getFlex());
	}
	
	@Override
	public VariableData crystalise() {
		return new ComponentNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.COMPONENT_FROM_STRING_DECODED.get();
	}

}