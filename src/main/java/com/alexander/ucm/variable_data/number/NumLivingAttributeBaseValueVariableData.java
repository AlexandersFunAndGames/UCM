package com.alexander.ucm.variable_data.number;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;
import com.alexander.ucm.variable_data.bool.BoolNewVariableData;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

public class NumLivingAttributeBaseValueVariableData extends VariableData {

	public final VariableData entity;
	public final VariableData attribute;
	
	public NumLivingAttributeBaseValueVariableData(VariableData entity, VariableData attribute) {
		this.entity = entity;
		this.attribute = attribute;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		tag.put("Attribute", attribute.save());
		return tag;
	}
	
	public static NumLivingAttributeBaseValueVariableData load(CompoundTag tag) {
		return new NumLivingAttributeBaseValueVariableData(VariableData.fromReg(tag.getCompound("Entity")), VariableData.fromReg(tag.getCompound("Attribute")));
	}
	
	@Override
	public Object get() {
		LivingEntity e = entity.<LivingEntity>getFlex();
		return e.getAttributes().getInstance(e.level().registryAccess().registry(Registries.ATTRIBUTE).get().get(ResourceLocation.parse(attribute.getFlex()))).getBaseValue();
	}
	
	@Override
	public void set(VariableData setTo) {
		LivingEntity e = entity.<LivingEntity>getFlex();
		e.getAttributes().getInstance(e.level().registryAccess().registry(Registries.ATTRIBUTE).get().get(ResourceLocation.parse(attribute.getFlex()))).setBaseValue(setTo.getFlex());
	}

	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.NUM_LIVING_ATTRIBUTE_BASE_VALUE.get();
	}

}
