package com.alexander.ucm.variable_data.misc;

import java.util.UUID;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

public class RemoveAttributeModifierFromLivingVariableData extends VariableData {

	public final VariableData entity;
	public final VariableData attribute;
	public final VariableData modifierUUID;
	
	public RemoveAttributeModifierFromLivingVariableData(VariableData entity, VariableData attribute, VariableData modifierUUID) {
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
	
	public static RemoveAttributeModifierFromLivingVariableData load(CompoundTag tag) {
		return new RemoveAttributeModifierFromLivingVariableData(VariableData.fromReg(tag.getCompound("Entity")), VariableData.fromReg(tag.getCompound("Attribute")), VariableData.fromReg(tag.getCompound("ModifierUUID")));
	}
	
	
	@Override
	public Object get() {
		LivingEntity e = entity.<LivingEntity>getFlex();
		e.getAttributes().getInstance(e.level().registryAccess().registry(Registries.ATTRIBUTE).get().get(ResourceLocation.parse(attribute.getFlex()))).removeModifier(UUID.fromString(modifierUUID.getFlex()));
		return null;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.REMOVE_ATTRIBUTE_MODIFIER_FROM_LIVING.get();
	}

}
