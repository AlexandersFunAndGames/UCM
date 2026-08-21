package com.alexander.ucm.variable_data.string;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

public class StringLivingHandUsingItemVariableData extends VariableData {

	public final VariableData entity;
	
	public StringLivingHandUsingItemVariableData(VariableData entity) {
		this.entity = entity;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		return tag;
	}
	
	public static StringLivingHandUsingItemVariableData load(CompoundTag tag) {
		return new StringLivingHandUsingItemVariableData(VariableData.fromReg(tag.getCompound("Entity")));
	}
	
	@Override
	public Object get() {
		return entity.<LivingEntity>getFlex().getUsedItemHand();
	}

	@Override
	public VariableData crystalise() {
		return new StringNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.STRING_LIVING_HAND_USING_ITEM.get();
	}

}
