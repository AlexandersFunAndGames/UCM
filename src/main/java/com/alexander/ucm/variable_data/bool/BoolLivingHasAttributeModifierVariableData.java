package com.alexander.ucm.variable_data.bool;

import java.util.UUID;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

public class BoolLivingHasAttributeModifierVariableData extends VariableData {

	public final VariableData entity;
	public final VariableData attribute;
	public final VariableData modifierUUID;
	
	public BoolLivingHasAttributeModifierVariableData(VariableData entity, VariableData attribute, VariableData modifierUUID) {
		this.entity = entity;
		this.attribute = attribute;
		this.modifierUUID = modifierUUID;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		tag.put("Attribute", attribute.save());
		tag.put("ModifierUUID", modifierUUID.save());
		return tag;
	}
	
	public static BoolLivingHasAttributeModifierVariableData load(CompoundTag tag) {
		return new BoolLivingHasAttributeModifierVariableData(VariableData.fromReg(tag.getCompound("Entity")), VariableData.fromReg(tag.getCompound("Attribute")), VariableData.fromReg(tag.getCompound("ModifierUUID")));
	}
	
	
	@Override
	public Object get() {
		LivingEntity e = entity.<LivingEntity>getFlex();
		return e.getAttributes().getInstance(e.level().registryAccess().registry(Registries.ATTRIBUTE).get().get(ResourceLocation.parse(attribute.getFlex()))).getModifier(UUID.fromString(modifierUUID.getFlex())) != null;
	}
	
	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_LIVING_HAS_ATTRIBUTE_MODIFIER.get();
	}

}
