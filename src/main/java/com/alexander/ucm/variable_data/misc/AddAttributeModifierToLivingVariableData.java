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

public class AddAttributeModifierToLivingVariableData extends VariableData {

	public final VariableData entity;
	public final VariableData attribute;
	public final VariableData modifierUUID;
	public final VariableData amount;
	public final VariableData operation;
	
	public AddAttributeModifierToLivingVariableData(VariableData entity, VariableData attribute, VariableData modifierUUID, VariableData amount, VariableData operation) {
		this.entity = entity;
		this.attribute = attribute;
		this.modifierUUID = modifierUUID;
		this.amount = amount;
		this.operation = operation;
	}
	
	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		tag.put("Attribute", attribute.save());
		tag.put("ModifierUUID", modifierUUID.save());
		tag.put("Amount", amount.save());
		tag.put("Operation", operation.save());
		return tag;
	}
	
	public static AddAttributeModifierToLivingVariableData load(CompoundTag tag) {
		return new AddAttributeModifierToLivingVariableData(VariableData.fromReg(tag.getCompound("Entity")), VariableData.fromReg(tag.getCompound("Attribute")), VariableData.fromReg(tag.getCompound("ModifierUUID")), VariableData.fromReg(tag.getCompound("Amount")), VariableData.fromReg(tag.getCompound("Operation")));
	}
	
	
	@Override
	public Object get() {
		LivingEntity e = entity.<LivingEntity>getFlex();
		AttributeModifier.Operation op = null;
		for (AttributeModifier.Operation o : AttributeModifier.Operation.values()) {
			if (o.name().equalsIgnoreCase(operation.getFlex())) {
				op = o;
				break;
			}
		}
		e.getAttributes().getInstance(e.level().registryAccess().registry(Registries.ATTRIBUTE).get().get(ResourceLocation.parse(attribute.getFlex()))).addPermanentModifier(
				new AttributeModifier(UUID.fromString(modifierUUID.getFlex()), "Custom modifier", amount.<Number>getFlex().doubleValue(), op));
		return null;
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.ADD_ATTRIBUTE_MODIFIER_TO_LIVING.get();
	}

}
