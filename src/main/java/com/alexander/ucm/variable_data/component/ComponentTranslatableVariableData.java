package com.alexander.ucm.variable_data.component;

import java.util.List;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

public class ComponentTranslatableVariableData extends VariableData {

	public final VariableData translationKey;
	public final VariableData referencedData;
	
	public ComponentTranslatableVariableData(VariableData translationKey, VariableData referencedData) {
		this.translationKey = translationKey;
		this.referencedData = referencedData;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("TranslationKey", translationKey.save());
		tag.put("ReferencedData", referencedData.save());
		return tag;
	}
	
	public static ComponentTranslatableVariableData load(CompoundTag tag) {
		return new ComponentTranslatableVariableData(VariableData.fromReg(tag.getCompound("TranslationKey")), VariableData.fromReg(tag.getCompound("ReferencedData")));
	}
	
	@Override
	public Object get() {
		List<VariableData> list = referencedData.<List<VariableData>>getFlex();
		Object[] array = new Object[list.size()];
		for (int i = 0; i < list.size(); i++) {
			array[i] = list.get(i).getFlex();
		}
		return Component.translatable(translationKey.<String>getFlex(), array);
	}
	
	@Override
	public VariableData crystalise() {
		return new ComponentNewVariableData(getFlex());
	}

	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.COMPONENT_TRANSLATABLE.get();
	}

}