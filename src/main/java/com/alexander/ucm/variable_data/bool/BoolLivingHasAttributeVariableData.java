package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

public class BoolLivingHasAttributeVariableData extends VariableData {

	public final VariableData entity;
	public final VariableData attribute;
	
	public BoolLivingHasAttributeVariableData(VariableData entity, VariableData attribute) {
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
	
	public static BoolLivingHasAttributeVariableData load(CompoundTag tag) {
		return new BoolLivingHasAttributeVariableData(VariableData.fromReg(tag.getCompound("Entity")), VariableData.fromReg(tag.getCompound("Attribute")));
	}
	
	@Override
	public Object get() {
		LivingEntity e = entity.<LivingEntity>getFlex();
		return e.getAttributes().hasAttribute(e.level().registryAccess().registry(Registries.ATTRIBUTE).get().get(ResourceLocation.parse(attribute.getFlex())));
	}

	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_LIVING_HAS_ATTRIBUTE.get();
	}

}
