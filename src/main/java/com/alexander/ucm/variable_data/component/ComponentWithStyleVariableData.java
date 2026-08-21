package com.alexander.ucm.variable_data.component;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public class ComponentWithStyleVariableData extends VariableData {

	public final VariableData component;
	public final VariableData style;
	
	public ComponentWithStyleVariableData(VariableData component, VariableData style) {
		this.component = component;
		this.style = style;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Component", component.save());
		tag.put("Style", style.save());
		return tag;
	}
	
	public static ComponentWithStyleVariableData load(CompoundTag tag) {
		return new ComponentWithStyleVariableData(VariableData.fromReg(tag.getCompound("Component")), VariableData.fromReg(tag.getCompound("Style")));
	}
	
	@Override
	public Object get() {
		return MutableComponent.create(component.<Component>getFlex().getContents()).withStyle(ChatFormatting.getByName(style.getFlex()));
	}
	
	@Override
	public VariableData crystalise() {
		return new ComponentNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.COMPONENT_WITH_STYLE.get();
	}

}
