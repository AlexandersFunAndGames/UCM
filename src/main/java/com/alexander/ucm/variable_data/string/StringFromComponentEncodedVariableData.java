package com.alexander.ucm.variable_data.string;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

public class StringFromComponentEncodedVariableData extends VariableData {

	public final VariableData component;
	
	public StringFromComponentEncodedVariableData(VariableData component) {
		this.component = component;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Component", component.save());
		return tag;
	}
	
	public static StringFromComponentEncodedVariableData load(CompoundTag tag) {
		return new StringFromComponentEncodedVariableData(VariableData.fromReg(tag.getCompound("Component")));
	}
	
	@Override
	public Object get() {
		return Component.Serializer.toJson(component.getFlex());
	}
	
	@Override
	public VariableData crystalise() {
		return new StringNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.STRING_FROM_COMPONENT_ENCODED.get();
	}

}
