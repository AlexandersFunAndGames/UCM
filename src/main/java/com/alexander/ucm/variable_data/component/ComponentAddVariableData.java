package com.alexander.ucm.variable_data.component;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public class ComponentAddVariableData extends VariableData {

	public final VariableData a;
	public final VariableData b;
	
	public ComponentAddVariableData(VariableData a, VariableData b) {
		this.a = a;
		this.b = b;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("A", a.save());
		tag.put("B", b.save());
		return tag;
	}
	
	public static ComponentAddVariableData load(CompoundTag tag) {
		return new ComponentAddVariableData(VariableData.fromReg(tag.getCompound("A")), VariableData.fromReg(tag.getCompound("B")));
	}
	
	@Override
	public Object get() {
		return MutableComponent.create(a.<Component>getFlex().getContents()).append(b.<Component>getFlex());
	}
	
	@Override
	public VariableData crystalise() {
		return new ComponentNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.COMPONENT_ADD.get();
	}

}
