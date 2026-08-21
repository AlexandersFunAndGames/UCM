package com.alexander.ucm.variable_data.bool;

import com.alexander.ucm.init.VariableDataTypeInit;
import com.alexander.ucm.variable_data.VariableData;
import com.alexander.ucm.variable_data.VariableDataType;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

public class BoolRemoveEffectFromLivingVariableData extends VariableData {

	public final VariableData entity;
	public final VariableData effect;
	
	public BoolRemoveEffectFromLivingVariableData(VariableData entity, VariableData effect) {
		this.entity = entity;
		this.effect = effect;
	}

	@Override
	public CompoundTag save() {
		CompoundTag tag = super.save();
		tag.put("Entity", entity.save());
		tag.put("Effect", effect.save());
		return tag;
	}
	
	public static BoolRemoveEffectFromLivingVariableData load(CompoundTag tag) {
		return new BoolRemoveEffectFromLivingVariableData(VariableData.fromReg(tag.getCompound("Entity")), VariableData.fromReg(tag.getCompound("Effect")));
	}
	
	@Override
	public Object get() {
		LivingEntity e = entity.<LivingEntity>getFlex();
		return e.removeEffect(e.level().registryAccess().registry(Registries.MOB_EFFECT).get().get(ResourceLocation.parse(effect.getFlex())));
	}
	
	@Override
	public VariableData crystalise() {
		return new BoolNewVariableData(getFlex());
	}
	
	@Override
	public VariableDataType<?> type() {
		return VariableDataTypeInit.BOOL_REMOVE_EFFECT_FROM_LIVING.get();
	}

}