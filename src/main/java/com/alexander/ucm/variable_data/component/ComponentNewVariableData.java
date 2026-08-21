package com.alexander.ucm.variable_data.component;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

public class ComponentNewVariableData extends VariableData {

	public Component value;
	
	public ComponentNewVariableData(Component value) {
		this.value = value;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.putString("Value", Component.Serializer.toJson(value));
		return tag;
	}
	
	public static ComponentNewVariableData load(CompoundTag tag) {
		return new ComponentNewVariableData(Component.Serializer.fromJson(tag.getString("Value")));
	}

	@Override
	public Object get() {
		return value;
	}
	
	@Override
	public void set(VariableData setTo) {
		value = setTo.getFlex();
	}
	
	@Override
	public VariableData crystalise() {
		return this;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.COMPONENT_NEW.get();
	}

}